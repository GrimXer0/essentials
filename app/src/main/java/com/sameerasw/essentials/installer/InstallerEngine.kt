/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerEngine.kt
 * Description: PackageInstaller session pipeline (staging with progress, commit, status
 * broadcast resolution and error mapping) ported from InstallerX Revived's non-privileged
 * installer path.
 */

package com.sameerasw.essentials.installer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.sameerasw.essentials.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Result of a staged install attempt. */
data class InstallOutcome(
    val status: Int,
    val message: String?,
) {
    val isSuccess: Boolean get() = status == PackageInstaller.STATUS_SUCCESS
}

/** Described install failure: preferred string resource, else the system's raw message. */
data class DescribedError(
    val messageRes: Int?,
    val rawMessage: String?,
)

/** Progress signals emitted while an install is running. */
sealed interface InstallProgress {
    /** Bytes streamed into the session so far, fraction of the whole set in 0f..1f. */
    data class Staging(val fraction: Float) : InstallProgress

    /** Session committed; waiting for the system's verdict. */
    data object Committing : InstallProgress
}

/** Performs plain session-based installs without any privileged backend. */
object InstallerEngine {
    private const val TAG = "InstallerEngine"
    private const val ACTION_INSTALL_RESULT = "com.sameerasw.essentials.installer.INSTALL_RESULT"
    private const val COMMIT_TIMEOUT_MS = 10 * 60 * 1000L

    /** Synthetic statuses for conditions detected locally. */
    const val STATUS_MISSING_PERMISSION = -100
    const val STATUS_TIMEOUT = -101
    const val STATUS_EXCEPTION = -102
    const val STATUS_PRIVILEGED = -103
    const val STATUS_PRIVILEGED_DENIED = -104

    /**
     * Stages and commits [set] through a fresh PackageInstaller session.
     *
     * @param context [Context] Any context.
     * @param set [ApkSet] Base APK plus splits.
     * @param packageName [String] Package id (for session association).
     * @param onProgress [InstallProgress] callback for UI progress.
     * @return [InstallOutcome] Final system status.
     */
    suspend fun install(
        context: Context,
        set: ApkSet,
        packageName: String,
        requireUserAction: Boolean = true,
        onProgress: (InstallProgress) -> Unit,
    ): InstallOutcome {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !pm.canRequestPackageInstalls()) {
            return InstallOutcome(STATUS_MISSING_PERMISSION, null)
        }
        return withContext(Dispatchers.IO) {
            val files = dedupeNames(set.allFiles)
            val total = set.totalSize.coerceAtLeast(1L)
            var session: PackageInstaller.Session? = null
            var sessionId = -1
            try {
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    params.setInstallReason(PackageManager.INSTALL_REASON_USER)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { params.setInstallerPackageName(context.packageName) }
                    if (!requireUserAction) {
                        // InstallerX-style seamless path: only honored when Essentials holds
                        // UPDATE_PACKAGES_WITHOUT_USER_ACTION (installer role); otherwise the
                        // system keeps its usual confirmation flow.
                        runCatching {
                            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                        }
                    }
                }

                sessionId = pm.packageInstaller.createSession(params)
                session = pm.packageInstaller.openSession(sessionId)

                var written = 0L
                for ((file, name) in files) {
                    session.openWrite(name, 0, file.length()).use { output ->
                        file.inputStream().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count <= 0) break
                                output.write(buffer, 0, count)
                                written += count
                                onProgress(InstallProgress.Staging((written.toFloat() / total).coerceIn(0f, 1f)))
                            }
                        }
                        runCatching { session.fsync(output) }
                    }
                }

                onProgress(InstallProgress.Committing)
                commitAndWait(context, sessionId, session)
            } catch (e: Exception) {
                Log.w(TAG, "Install failed", e)
                runCatching { if (sessionId >= 0) pm.packageInstaller.abandonSession(sessionId) }
                InstallOutcome(STATUS_EXCEPTION, e.localizedMessage)
            } finally {
                runCatching { session?.close() }
            }
        }
    }

    /**
     * Builds the system delete intent. Silent session-based uninstalls are reserved to the
     * installer role/root on stock Android, so the plain engine mirrors other unprivileged
     * installers and hands the final removal step to the system uninstaller UI.
     *
     * @param packageName [String] Package to remove.
     * @return [Intent] ACTION_DELETE package intent.
     */
    fun systemUninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Commits a session that the system already staged (CONFIRM_INSTALL flow when Essentials
     * acts as the selected package installer).
     *
     * @param context [Context] Any context.
     * @param sessionId [Int] System-provided session id.
     * @return [InstallOutcome] Final system status.
     */
    suspend fun commitStagedSession(
        context: Context,
        sessionId: Int,
    ): InstallOutcome =
        withContext(Dispatchers.IO) {
            try {
                context.packageManager.packageInstaller.openSession(sessionId).use { session ->
                    commitAndWait(context, sessionId, session)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Staged session commit failed", e)
                InstallOutcome(STATUS_EXCEPTION, e.localizedMessage)
            }
        }

    // Hidden-from-SDK system status codes we still map explicitly.
    private const val SYSTEM_FAILURE_ABORTED_CHANGE_REQUIRED = 10
    private const val SYSTEM_FAILURE_ABORTED_DEVICE_OWNER = 11
    private const val SYSTEM_FAILURE_ABORTED_NO_STORAGE = 12
    private const val SYSTEM_FAILURE_ABORTED_USER = 13
    private const val SYSTEM_FAILURE_UPDATE_SYSTEM_APP = 15

    /** Maps a system/synthetic status code to a user-facing description. */
    fun describe(
        status: Int,
        message: String?,
    ): DescribedError =
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> DescribedError(null, null)
            PackageInstaller.STATUS_PENDING_USER_ACTION -> DescribedError(R.string.installer_err_user_action, message)
            PackageInstaller.STATUS_FAILURE_ABORTED -> DescribedError(R.string.installer_err_aborted, message)
            PackageInstaller.STATUS_FAILURE_INVALID -> DescribedError(R.string.installer_err_invalid_apk, message)
            PackageInstaller.STATUS_FAILURE_BLOCKED -> DescribedError(R.string.installer_err_aborted, message)
            PackageInstaller.STATUS_FAILURE_CONFLICT -> DescribedError(R.string.installer_err_conflict, message)
            PackageInstaller.STATUS_FAILURE_STORAGE -> DescribedError(R.string.installer_err_storage, message)
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> DescribedError(R.string.installer_err_timeout, message)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> DescribedError(R.string.installer_err_incompatible, message)
            SYSTEM_FAILURE_ABORTED_USER -> DescribedError(R.string.installer_err_aborted_user, message)
            SYSTEM_FAILURE_ABORTED_NO_STORAGE -> DescribedError(R.string.installer_err_storage, message)
            SYSTEM_FAILURE_ABORTED_DEVICE_OWNER -> DescribedError(R.string.installer_err_aborted, message)
            SYSTEM_FAILURE_ABORTED_CHANGE_REQUIRED -> DescribedError(R.string.installer_err_aborted, message)
            SYSTEM_FAILURE_UPDATE_SYSTEM_APP -> DescribedError(R.string.installer_err_incompatible, message)
            PackageInstaller.STATUS_FAILURE -> DescribedError(R.string.installer_err_generic, message)
            STATUS_MISSING_PERMISSION -> DescribedError(R.string.installer_err_missing_permission, null)
            STATUS_TIMEOUT -> DescribedError(R.string.installer_err_timeout, null)
            STATUS_EXCEPTION -> DescribedError(R.string.installer_err_generic, message)
            STATUS_PRIVILEGED -> DescribedError(R.string.installer_err_privileged, message)
            STATUS_PRIVILEGED_DENIED -> DescribedError(R.string.installer_err_privileged_denied, null)
            else -> DescribedError(R.string.installer_err_generic, message ?: "status $status")
        }

    /**
     * Extracts the system confirmation (CONFIRM_INSTALL) intent from a session status broadcast.
     * PackageInstaller.EXTRA_INTENT is hidden; both published key spellings are checked.
     *
     * @param intent [Intent] Status broadcast intent.
     * @return [Intent] Confirmation UI intent or null.
     */
    private fun confirmIntentFrom(intent: Intent): Intent? {
        for (key in arrayOf("android.content.pm.extra.INTENT", Intent.EXTRA_INTENT)) {
            val value =
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(key, Intent::class.java)
                } else {
                    intent.getParcelableExtra(key)
                }
            if (value != null) return value
        }
        return null
    }

    private suspend fun commitAndWait(
        context: Context,
        sessionId: Int,
        session: PackageInstaller.Session,
    ): InstallOutcome =
        withContext(Dispatchers.Main) {
            withTimeoutOrNull(COMMIT_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    val receiver =
                        object : BroadcastReceiver() {
                            override fun onReceive(
                                receiverContext: Context,
                                intent: Intent,
                            ) {
                                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                                Log.i(TAG, "Install result: status=$status message=$message")
                                // The system (installer role) may attach a CONFIRM_INSTALL intent
                                // alongside PENDING_USER_ACTION or even a failure status when it
                                // refuses to install silently for a non-role installer. Launch the
                                // role app's confirmation UI and keep waiting for the session's
                                // final status instead of surfacing a premature failure.
                                val confirm = confirmIntentFrom(intent)
                                if (confirm != null) {
                                    val launched =
                                        runCatching {
                                            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                        }.onFailure { Log.w(TAG, "Confirmation UI launch failed", it) }.isSuccess
                                    if (launched || status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                                        return
                                    }
                                }
                                runCatching { context.unregisterReceiver(this) }
                                if (cont.isActive) cont.resume(InstallOutcome(status, message))
                            }
                        }
                    ContextCompat.registerReceiver(
                        context,
                        receiver,
                        IntentFilter(ACTION_INSTALL_RESULT),
                        ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                    val callback =
                        PendingIntent.getBroadcast(
                            context,
                            sessionId,
                            Intent(ACTION_INSTALL_RESULT).setPackage(context.packageName),
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                PendingIntent.FLAG_MUTABLE
                            } else {
                                0
                            },
                        )
                    try {
                        session.commit(callback.intentSender)
                    } catch (e: Exception) {
                        runCatching { context.unregisterReceiver(receiver) }
                        if (cont.isActive) {
                            cont.resume(InstallOutcome(STATUS_EXCEPTION, e.localizedMessage))
                        }
                    }
                }
            } ?: InstallOutcome(STATUS_TIMEOUT, null)
        }

    /** Ensures unique per-session staging names. */
    private fun dedupeNames(files: List<File>): List<Pair<File, String>> {
        val used = mutableSetOf<String>()
        return files.map { file ->
            var name = file.name
            var index = 1
            while (!used.add(name)) {
                name = file.nameWithoutExtension + "_" + index++ + "." + file.extension
            }
            file to name
        }
    }
}
