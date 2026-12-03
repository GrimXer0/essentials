/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: PrivilegedInstaller.kt
 * Description: Privileged install path for the built-in package installer. Drives the shell
 * package-session commands (pm install-create/-write/-commit) through the app-wide shell layer
 * (Shizuku / Shevery / root), which installs silently — no system confirmation UI — and can
 * elevate installs with grant-all, downgrade, low-target-sdk bypass and all-user modes.
 * Every extra is negotiated: unsupported flags are dropped and the session retried.
 */

package com.sameerasw.essentials.installer

import android.content.Context
import android.content.pm.PackageInstaller
import android.util.Log
import com.sameerasw.essentials.utils.ShellUtils
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** One privileged install request. */
data class PrivilegedFlags(
    val grantAll: Boolean = false,
    val forceDowngrade: Boolean = false,
    val bypassLowTargetSdk: Boolean = false,
    val allUsers: Boolean = false,
)

/** Privileged installer on top of [ShellUtils] (Shizuku / Shevery / root shell). */
object PrivilegedInstaller {
    private const val TAG = "PrivilegedInstaller"
    private const val WRITE_TIMEOUT_MS = 120_000L

    /** True when a privileged shell with granted permission is reachable right now. */
    fun isAvailable(context: Context): Boolean =
        runCatching { ShellUtils.isAvailable(context) && ShellUtils.hasPermission(context) }.getOrDefault(false)

    /**
     * Installs [set] through a shell-owned package session.
     *
     * @param context [Context] Any context.
     * @param set [ApkSet] Base APK plus splits.
     * @param flags [PrivilegedFlags] Desired elevations; unsupported ones are dropped on retry.
     * @param onProgress Progress callback mirroring the plain engine.
     * @return [InstallOutcome] Same vocabulary as [InstallerEngine.install].
     */
    suspend fun install(
        context: Context,
        set: ApkSet,
        flags: PrivilegedFlags,
        onProgress: (InstallProgress) -> Unit,
    ): InstallOutcome {
        if (!isAvailable(context)) {
            return InstallOutcome(InstallerEngine.STATUS_PRIVILEGED_DENIED, null)
        }
        return withContext(Dispatchers.IO) {
            val files = dedupeNames(set.allFiles)
            val total = set.totalSize.coerceAtLeast(1L)

            // Negotiate flags: full set (+users) -> full -> grant-only -> bare session.
            val userIds = if (flags.allUsers) allUserIds(context) else null
            val full = activeFlags(flags, grantAll = true, downgrade = true, bypass = true)
            val grantOnly = activeFlags(flags, grantAll = true, downgrade = false, bypass = false)
            val attempts =
                buildList {
                    if (userIds != null) add(full + listOf("--user", userIds))
                    add(full)
                    add(grantOnly)
                    add(emptyList())
                }.distinct()

            var sessionId = -1
            var lastError = ""
            for (extras in attempts) {
                val create =
                    exec(
                        context,
                        buildString {
                            append("pm install-create -S ").append(total)
                            extras.forEach { append(' ').append(it) }
                        },
                    )
                val match = Regex("\\[(\\d+)]").find(create.stdout)
                if (create.exit == 0 && match != null) {
                    sessionId = match.groupValues[1].toInt()
                    break
                }
                lastError = (create.stderr + create.stdout).trim()
                Log.w(TAG, "install-create rejected ($lastError)")
            }
            if (sessionId < 0) {
                return@withContext InstallOutcome(InstallerEngine.STATUS_PRIVILEGED, lastError.ifBlank { "install-create failed" })
            }

            // Stream every APK into the session.
            var written = 0L
            for ((file, name) in files) {
                val proc =
                    runCatching {
                        ShellUtils.newProcess(
                            context,
                            arrayOf("sh", "-c", "pm install-write -S ${file.length()} $sessionId $name -"),
                            null,
                            notifyOnError = false,
                        )
                    }.getOrNull()
                        ?: run {
                            exec(context, "pm install-abandon $sessionId")
                            return@withContext InstallOutcome(InstallerEngine.STATUS_PRIVILEGED, "install-write unavailable")
                        }
                var streamed = false
                try {
                    val output: java.io.OutputStream = proc.outputStream
                    val input: java.io.InputStream = file.inputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        written += count
                        onProgress(InstallProgress.Staging((written.toFloat() / total).coerceIn(0f, 1f)))
                    }
                    output.flush()
                    input.close()
                    streamed = true
                } catch (_: Throwable) {
                    streamed = false
                }
                val exit = runCatching { proc.waitFor() }.getOrDefault(-1)
                if (!streamed || exit != 0) {
                    val err = runCatching { proc.errorStream.readBytes().decodeToString() }.getOrDefault("")
                    exec(context, "pm install-abandon $sessionId")
                    return@withContext InstallOutcome(InstallerEngine.STATUS_PRIVILEGED, err.ifBlank { "install-write failed ($name)" })
                }
            }

            onProgress(InstallProgress.Committing)
            val commit = exec(context, "pm install-commit $sessionId")
            if (commit.exit == 0) {
                InstallOutcome(PackageInstaller.STATUS_SUCCESS, null)
            } else {
                InstallOutcome(
                    InstallerEngine.STATUS_PRIVILEGED,
                    (commit.stderr + commit.stdout).trim().ifBlank { "install-commit failed" },
                )
            }
        }
    }

    /** Human name of the backing manager for status text. */
    fun providerName(context: Context): String {
        val root = runCatching { ShellUtils.isRootEnabled(context) && com.sameerasw.essentials.utils.RootUtils.isRootAvailable() }.getOrDefault(false)
        if (root) return "Root"
        val pkg = runCatching { com.sameerasw.essentials.utils.ShizukuUtils.getShizukuPackageName(context) }.getOrDefault("")
        return if (pkg == "com.hamondev.shevery") "Shevery" else "Shizuku"
    }

    // --- internals -------------------------------------------------------------------------

    private data class ExecResult(val exit: Int, val stdout: String, val stderr: String)

    private fun activeFlags(
        flags: PrivilegedFlags,
        grantAll: Boolean,
        downgrade: Boolean,
        bypass: Boolean,
    ): List<String> =
        buildList {
            if (flags.grantAll && grantAll) add("-g")
            if (flags.forceDowngrade && downgrade) {
                add("-d")
                add("--force-downgrade")
            }
            if (flags.bypassLowTargetSdk && bypass) add("--bypass-low-target-sdk-block")
        }

    /** `pm list users` ids joined for --user (e.g. "0,10,11"); null when unknown. */
    private fun allUserIds(context: Context): String? {
        val out = exec(context, "pm list users").stdout
        val ids = Regex("\\{(\\d+):").findAll(out).map { it.groupValues[1] }.toList()
        return ids.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    private fun exec(
        context: Context,
        command: String,
    ): ExecResult {
        val proc =
            runCatching {
                ShellUtils.newProcess(context, arrayOf("sh", "-c", command), null, notifyOnError = false)
            }.getOrNull() ?: return ExecResult(-1, "", "shell unavailable")
        return try {
            val stdout = runCatching { proc.inputStream.readBytes().decodeToString() }.getOrDefault("")
            val stderr = runCatching { proc.errorStream.readBytes().decodeToString() }.getOrDefault("")
            val exit = runCatching { proc.waitFor() }.getOrDefault(-1)
            ExecResult(exit, stdout, stderr)
        } finally {
            runCatching { proc.destroy() }
        }
    }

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
