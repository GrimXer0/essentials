/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerActivity.kt
 * Description: Transparent dialog activity that receives APK/XAPK/APKS/APKM/ZIP install intents
 * (and package: delete intents) and drives the InstallerX Revived stage machine:
 * resolving → preparing → analysing → choice → prepare → extended menu → installing →
 * success/failed/completed, plus the uninstall chain. The chrome and every stage dialog are
 * ported 1:1 from InstallerX Revived's DialogPage/dialogGenerateParams.
 */

package com.sameerasw.essentials.ui.features.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sameerasw.essentials.R
import com.sameerasw.essentials.installer.ApkSourceResolver
import com.sameerasw.essentials.installer.DescribedError
import com.sameerasw.essentials.installer.InstallerComponents
import com.sameerasw.essentials.installer.InstallerEngine
import com.sameerasw.essentials.installer.InstallProgress
import com.sameerasw.essentials.installer.ProfileInstallMode
import com.sameerasw.essentials.installer.PackageAnalysis
import com.sameerasw.essentials.installer.PackageAnalyzer
import com.sameerasw.essentials.installer.PrivilegedFlags
import com.sameerasw.essentials.installer.PrivilegedInstaller
import com.sameerasw.essentials.installer.UninstallInfo
import com.sameerasw.essentials.installer.ui.BatchResult
import com.sameerasw.essentials.installer.ui.Chip
import com.sameerasw.essentials.installer.ui.ErrorTextBlock
import com.sameerasw.essentials.installer.ui.InstallStage
import com.sameerasw.essentials.installer.ui.InstallerActions
import com.sameerasw.essentials.installer.ui.InstallerUiConfig
import com.sameerasw.essentials.installer.ui.InstallerUiState
import com.sameerasw.essentials.installer.ui.PositionDialog
import com.sameerasw.essentials.installer.ui.staggered
import com.sameerasw.essentials.installer.ui.stageDialogParams
import com.sameerasw.essentials.ui.theme.EssentialsTheme
import com.sameerasw.essentials.viewmodels.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Transparent dialog host for the built-in package installer. The UI mirrors InstallerX
 * Revived's [com.rosan.installer.ui.page.main.installer.dialog.DialogPage] one-to-one.
 */
class InstallerActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        window.setBackgroundDrawableResource(android.R.color.transparent)

        startFlow()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!isFinishing) recreate()
    }

    private fun startFlow() {
        val sessionId = intent?.getIntExtra(PackageInstaller.EXTRA_SESSION, -1) ?: -1
        val uris = extractUris(intent)
        val deletePackage = extractDeletePackage(intent)
        if (sessionId < 0 && uris.isEmpty() && deletePackage == null) {
            finish()
            return
        }

        enableEdgeToEdge()
        setContent {
            val mainViewModel: MainViewModel = viewModel()
            val context = LocalContext.current
            LaunchedEffect(Unit) { mainViewModel.check(context) }
            val isPitchBlackThemeEnabled by mainViewModel.isPitchBlackThemeEnabled
            EssentialsTheme(pitchBlackTheme = isPitchBlackThemeEnabled) {
                InstallDialogHost(
                    stagedSessionId = sessionId.takeIf { it >= 0 },
                    uris = uris,
                    deletePackage = deletePackage,
                    sourcePackage = callingPackage ?: launchedFromPackageSafe(),
                    onFinish = { finish() },
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /** Best-effort launch source for profile scopes (InstallerX: ConfigResolver, simplified). */
    private fun launchedFromPackageSafe(): String? =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                launchedFromPackage
            } else {
                null
            }
        }.getOrNull()

    private fun extractUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(getParcelableExtra(intent, Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE ->
                intent.clipData?.let { clip ->
                    (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                } ?: listOfNotNull(intent.data)

            else -> listOfNotNull(intent.data)
        }
    }

    private fun extractDeletePackage(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_DELETE) return null
        return intent.data?.schemeSpecificPart?.ifBlank { null }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableExtra(
        intent: Intent,
        name: String,
    ): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(name, Uri::class.java)
        } else {
            intent.getParcelableExtra(name)
        }

    companion object {
        /** Survives the activity being backgrounded so installs keep running. */
        val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var backgroundActive = false
    }
}

/**
 * Host: owns the [InstallerUiState], dispatches the same actions InstallerX's view model does
 * and renders every stage through the ported [PositionDialog] chrome.
 */
@Composable
private fun InstallDialogHost(
    stagedSessionId: Int?,
    uris: List<Uri>,
    deletePackage: String?,
    sourcePackage: String?,
    requireUserAction: Boolean = true,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = remember { com.sameerasw.essentials.installer.InstallerProfileStore.resolve(context, sourcePackage) }
    var biometricPassed by remember { mutableStateOf(false) }
    var autoFlowDone by remember { mutableStateOf(false) }

    var state by remember {
        mutableStateOf(
            InstallerUiState(
                stage = when {
                    deletePackage != null -> InstallStage.Resolving
                    stagedSessionId != null -> InstallStage.WaitingUnknownSource
                    else -> InstallStage.Resolving
                },
            ),
        )
    }
    var showConfigChips by remember { mutableStateOf(false) }
    var lastStatus by remember { mutableIntStateOf(0) }
    var pendingInstallAfterGrant by remember { mutableStateOf(false) }

    // The resolved profile owns the session config (InstallerX: resolved config per source).
    LaunchedEffect(Unit) {
        state =
            state.copy(
                config =
                    InstallerUiConfig(
                        autoDelete = profile.autoDelete,
                        displaySdk = profile.displaySdk,
                        displaySize = profile.displaySize,
                    ),
            )
    }

    // Uninstall entry point (ACTION_DELETE package:...).
    LaunchedEffect(deletePackage) {
        val pkg = deletePackage ?: return@LaunchedEffect
        val info =
            withContext(Dispatchers.IO) {
                runCatching {
                    val pm = context.packageManager
                    val pi = pm.getPackageInfo(pkg, 0)
                    val ai = pi.applicationInfo ?: return@runCatching null
                    UninstallInfo(
                        packageName = pkg,
                        label = pm.getApplicationLabel(ai).toString(),
                        versionName = pi.versionName,
                        versionCode =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                pi.longVersionCode
                            } else {
                                pi.versionCode.toLong()
                            },
                        icon = runCatching { pm.getApplicationIcon(ai) }.getOrNull(),
                        isSystemApp =
                            (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                    )
                }.getOrNull()
            }
        if (info == null) {
            state =
                state.copy(
                    stage = InstallStage.UninstallFailed,
                    errorSummary = context.getString(R.string.error_no_package_to_uninstall),
                    errorDetail = pkg,
                )
        } else {
            state = state.copy(stage = InstallStage.UninstallReady, uninstallInfo = info)
        }
    }

    // Resolve + analyze pipeline (InstallerX: Resolving → Preparing → Analysing → Choice/Prepare).
    LaunchedEffect(uris.isEmpty()) {
        if (uris.isEmpty() || deletePackage != null) return@LaunchedEffect

        if (stagedSessionId != null) {
            // System-staged session reached us because Essentials is the selected installer.
            state = state.copy(stage = InstallStage.Installing, progress = -1f)
            val outcome = InstallerEngine.commitStagedSession(context, stagedSessionId)
            lastStatus = outcome.status
            state =
                if (outcome.isSuccess) {
                    state.copy(stage = InstallStage.InstallSuccess)
                } else {
                    val err = InstallerEngine.describe(outcome.status, outcome.message)
                    state.copy(
                        stage = InstallStage.InstallFailed,
                        errorSummary = err.resolveSummary(context),
                        errorDetail = err.rawMessage ?: "",
                    )
                }
            return@LaunchedEffect
        }

        state = state.copy(stage = InstallStage.Resolving)
        val sets =
            withContext(Dispatchers.IO) {
                runCatching { ApkSourceResolver.resolve(context, uris) }.getOrDefault(emptyList())
            }
        if (sets.isEmpty()) {
            state =
                state.copy(
                    stage = InstallStage.AnalyseFailed,
                    errorSummary = context.getString(R.string.installer_parse_failed),
                    errorDetail = uris.joinToString { it.toString() },
                )
            return@LaunchedEffect
        }

        state = state.copy(stage = InstallStage.Analysing)
        val analyses =
            withContext(Dispatchers.IO) {
                sets.mapNotNull { set -> runCatching { PackageAnalyzer.analyze(context, set) }.getOrNull() }
            }
        if (analyses.isEmpty()) {
            state =
                state.copy(
                    stage = InstallStage.AnalyseFailed,
                    errorSummary = context.getString(R.string.installer_err_invalid_apk),
                    errorDetail = sets.joinToString { it.base.name },
                )
            return@LaunchedEffect
        }

        val keys = analyses.map { it.packageName + it.fileName }.toMutableSet()
        state =
            if (analyses.size > 1) {
                state.copy(
                    stage = InstallStage.InstallChoice,
                    analyses = analyses,
                    selected = keys,
                )
            } else {
                state.copy(
                    stage = InstallStage.InstallPrepare,
                    analyses = analyses,
                    selected = keys,
                    currentIndex = 0,
                )
            }
    }

    // Resume support: unknown-source grant + background completion updates.
    LifecycleResumeEffect(Unit) {
        if (pendingInstallAfterGrant && hasInstallPermission(context)) {
            pendingInstallAfterGrant = false
            // Auto/Background profiles resume the flow after the permission grant.
            if (profile.installMode != com.sameerasw.essentials.installer.ProfileInstallMode.CONFIRM) {
                autoFlowDone = false
            }
            state = state.copy(stage = InstallStage.InstallPrepare, currentIndex = 0)
        }
        onPauseOrDispose {}
    }

    fun describeToState(
        context: android.content.Context,
        status: Int,
        message: String?,
    ) {
        lastStatus = status
        val err = InstallerEngine.describe(status, message)
        state =
            state.copy(
                stage = InstallStage.InstallFailed,
                errorSummary = err.resolveSummary(context),
                errorDetail = err.rawMessage ?: status.toString(),
            )
    }

    fun persistConfig() {
        saveConfig(context, state.config)
    }

    fun selectedAnalyses() = state.analyses.filter { state.selected.contains(it.packageName + it.fileName) }

    fun autoDeleteFiles(analysis: PackageAnalysis) {
        if (!state.config.autoDelete) return
        InstallerActivity.backgroundScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { analysis.apkSet.base.parentFile?.deleteRecursively() }
            }
        }
    }

    val blockedMessage = stringResource(R.string.installer_profile_blocked_sig)

    // Privileged path (Shizuku/Shevery/root): silent shell installs without the system UI.
    val privilegedPath = profile.usePrivileged && PrivilegedInstaller.isAvailable(context)

    fun proceedAfterAuth(
        runnable: List<PackageAnalysis>,
        blocked: List<PackageAnalysis>,
    ) {
        // Auto-background mode: leave the dialog behind before the queue starts.
        if (profile.installMode == com.sameerasw.essentials.installer.ProfileInstallMode.BACKGROUND &&
            !InstallerActivity.backgroundActive
        ) {
            InstallerActivity.backgroundActive = true
            postInstallerOngoing(
                context,
                context.getString(R.string.installer_notif_running_title),
                runnable.firstOrNull()?.label ?: "",
            )
            onFinish()
        }
        // Run on the process-wide scope so "run in background" keeps the queue alive.
        InstallerActivity.backgroundScope.launch {
            val results =
                blocked.map {
                    BatchResult(it.label, it.packageName, false, blockedMessage, it.packageName)
                }.toMutableList()
            for ((i, analysis) in runnable.withIndex()) {
                state =
                    state.copy(
                        stage = InstallStage.Installing,
                        progress = 0f,
                        batchCurrent = i + 1,
                        batchTotal = runnable.size + blocked.size,
                        installingLabel = analysis.label,
                        currentIndex = state.analyses.indexOf(analysis),
                    )
                val progressSink: (InstallProgress) -> Unit = { event ->
                    when (event) {
                        is InstallProgress.Staging -> state = state.copy(progress = event.fraction)
                        is InstallProgress.Committing -> state = state.copy(progress = 1f)
                    }
                }
                val outcome =
                    if (privilegedPath) {
                        PrivilegedInstaller.install(
                            context = context,
                            set = analysis.apkSet,
                            flags =
                                PrivilegedFlags(
                                    grantAll = profile.grantAllPermissions,
                                    forceDowngrade = profile.forceDowngrade,
                                    bypassLowTargetSdk = profile.bypassLowTargetSdk,
                                    allUsers = profile.allUsers,
                                ),
                            onProgress = progressSink,
                        )
                    } else {
                        InstallerEngine.install(
                            context = context,
                            set = analysis.apkSet,
                            packageName = analysis.packageName,
                            requireUserAction =
                                profile.installMode == ProfileInstallMode.CONFIRM && requireUserAction,
                            onProgress = progressSink,
                        )
                    }
                results +=
                    if (outcome.isSuccess) {
                        autoDeleteFiles(analysis)
                        BatchResult(analysis.label, analysis.packageName, true, "", "")
                    } else {
                        val err = InstallerEngine.describe(outcome.status, outcome.message)
                        BatchResult(
                            analysis.label,
                            analysis.packageName,
                            false,
                            err.resolveSummary(context),
                            err.rawMessage ?: outcome.status.toString(),
                        )
                    }
                if (outcome.isSuccess && runnable.size == 1 && blocked.isEmpty()) {
                    state = state.copy(stage = InstallStage.InstallSuccess)
                    if (InstallerActivity.backgroundActive) {
                        postInstallerResult(context, true, analysis.label)
                        onFinish()
                    }
                    return@launch
                }
                if (!outcome.isSuccess) {
                    describeToState(context, outcome.status, outcome.message)
                    if (InstallerActivity.backgroundActive) {
                        postInstallerResult(context, false, analysis.label)
                        onFinish()
                    }
                    return@launch
                }
            }
            state = state.copy(stage = InstallStage.InstallCompleted, batchResults = results)
            if (InstallerActivity.backgroundActive) {
                postInstallerResult(context, true, context.getString(R.string.installer_install_complete))
                onFinish()
            }
        }
    }

    fun runInstallQueue() {
        val queue = selectedAnalyses()
        if (queue.isEmpty()) return
        if (!privilegedPath && !hasInstallPermission(context)) {
            pendingInstallAfterGrant = true
            state = state.copy(stage = InstallStage.WaitingUnknownSource)
            return
        }
        // Profile policy: refuse updates signed by a different key (InstallerX: allowSigMismatch).
        val blocked = queue.filter { profile.blockSignatureMismatch && it.signatureMismatch }
        val runnable = queue.filterNot { it in blocked }
        if (runnable.isEmpty() && blocked.isNotEmpty()) {
            state =
                state.copy(
                    stage = InstallStage.InstallFailed,
                    errorSummary = blockedMessage,
                    errorDetail = blocked.joinToString { it.packageName },
                )
            return
        }
        // Profile policy: biometric gate before committing (InstallerX: requireBiometricAuth).
        if (profile.requireBiometric && !biometricPassed) {
            val activity =
                generateSequence<android.content.Context>(context) { (it as? android.content.ContextWrapper)?.baseContext }
                    .filterIsInstance<androidx.fragment.app.FragmentActivity>()
                    .firstOrNull()
            if (activity == null) {
                state =
                    state.copy(
                        stage = InstallStage.InstallFailed,
                        errorSummary = context.getString(R.string.installer_profile_auth_unavailable),
                        errorDetail = "",
                    )
                return
            }
            val prompt =
                androidx.biometric.BiometricPrompt(
                    activity,
                    androidx.core.content.ContextCompat.getMainExecutor(context),
                    object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                            biometricPassed = true
                            proceedAfterAuth(runnable, blocked)
                        }

                        override fun onAuthenticationError(
                            errorCode: Int,
                            errString: CharSequence,
                        ) {
                            state =
                                state.copy(
                                    stage = InstallStage.InstallFailed,
                                    errorSummary = context.getString(R.string.installer_profile_auth_failed),
                                    errorDetail = errString.toString(),
                                )
                        }
                    },
                )
            prompt.authenticate(
                androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                    .setTitle(context.getString(R.string.installer_profile_auth_title))
                    .setSubtitle(context.getString(R.string.installer_profile_auth_subtitle))
                    .setNegativeButtonText(context.getString(R.string.cancel))
                    .build(),
            )
            return
        }
        proceedAfterAuth(runnable, blocked)
    }

    val canOpenApp =
        state.stage == InstallStage.InstallSuccess &&
            state.current?.let { canLaunch(context, it.packageName) } == true

    // Auto/Background profiles start the queue as soon as the prepare stage is reached.
    LaunchedEffect(state.stage) {
        if (!autoFlowDone && state.stage == InstallStage.InstallPrepare) {
            val multiNeedsChoice = state.analyses.size > 1 && !profile.selectAllApps
            if (profile.installMode != com.sameerasw.essentials.installer.ProfileInstallMode.CONFIRM &&
                !multiNeedsChoice
            ) {
                autoFlowDone = true
                runInstallQueue()
            }
        }
    }

    val actions =
        remember(state.config, state.stage) {
            InstallerActions(
                close = {
                    if (InstallerActivity.backgroundActive) {
                        // Keep background installs running; closing simply leaves.
                    }
                    onFinish()
                },
                install = { runInstallQueue() },
                retryInstall = { runInstallQueue() },
                cancelInstall = {
                    onFinish()
                },
                moveBackground = {
                    InstallerActivity.backgroundActive = true
                    postInstallerOngoing(
                        context,
                        context.getString(R.string.installer_notif_running_title),
                        state.installingLabel ?: state.current?.label ?: "",
                    )
                    onFinish()
                },
                goToChoice = {
                    state = state.copy(stage = InstallStage.InstallChoice)
                },
                goToPrepare = {
                    state =
                        state.copy(
                            stage = InstallStage.InstallPrepare,
                            currentIndex =
                                state.analyses.indexOfFirst {
                                    state.selected.contains(it.packageName + it.fileName)
                                }.coerceAtLeast(0),
                        )
                },
                toggleSelection = { key ->
                    val selected = state.selected.toMutableSet()
                    val analysis = state.analyses.firstOrNull { it.packageName + it.fileName == key }
                    if (analysis != null) {
                        // Base APK + package group toggle together, other packages toggle alone.
                        if (selected.contains(key)) {
                            selected -= key
                        } else {
                            selected += key
                        }
                    }
                    state = state.copy(selected = selected)
                },
                showExtendedMenu = {
                    state = state.copy(stage = InstallStage.InstallExtendedMenu)
                },
                showPermissionList = {
                    state = state.copy(stage = InstallStage.InstallPermissionList)
                },
                backToExtendedMenu = {
                    state = state.copy(stage = InstallStage.InstallExtendedMenu)
                },
                openApp = {
                    state.current?.let { launchApp(context, it.packageName) }
                    onFinish()
                },
                openAppInfo = {
                    state.current?.packageName?.let { openAppInfo(context, it) }
                },
                allowUnknownSource = {
                    pendingInstallAfterGrant = true
                    openGrantSettings(context)
                },
                toggleConfig = { mutate ->
                    state = state.copy(config = state.config.mutate())
                    persistConfig()
                },
                uninstallNow = {
                    val pkg = state.uninstallInfo?.packageName ?: return@InstallerActions
                    state = state.copy(stage = InstallStage.Uninstalling)
                    val launched =
                        runCatching {
                            context.startActivity(
                                InstallerEngine.systemUninstallIntent(pkg),
                            )
                        }.isSuccess
                    if (launched) onFinish() else state = state.copy(stage = InstallStage.UninstallReady)
                },
                uninstallAndRetry = { keepData ->
                    val pkg = state.current?.packageName ?: return@InstallerActions
                    runCatching { context.startActivity(InstallerEngine.systemUninstallIntent(pkg)) }
                    onFinish()
                },
                openDeveloperSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }

    BackHandler(enabled = state.stage != InstallStage.Installing) { onFinish() }

    val params =
        stageDialogParams(
            state = state,
            actions = actions,
            showConfigChips = showConfigChips,
            toggleConfigChips = { showConfigChips = !showConfigChips },
            canOpen = canOpenApp,
            suggestions = {
                InstallFailureSuggestions(
                    state = state,
                    lastStatus = lastStatus,
                    actions = actions,
                )
            },
        )

    PositionDialog(
        onDismissRequest = {
            if (state.stage != InstallStage.Installing) onFinish()
        },
        centerIcon = widget(params.icon),
        centerTitle = widget(params.title),
        centerSubtitle = widget(params.subtitle),
        centerText = widget(params.text),
        centerContent = widget(params.content),
        centerButton = widget(params.buttons),
    )
}

@Composable
private fun widget(params: com.sameerasw.essentials.installer.ui.DialogInnerParams): (@Composable () -> Unit)? =
    params.content?.let { content -> { content() } }

/** Smart suggestion chips (InstallerX: ErrorSuggestions — unprivileged subset). */
@Composable
private fun InstallFailureSuggestions(
    state: InstallerUiState,
    lastStatus: Int,
    actions: InstallerActions,
) {
    val context = LocalContext.current
    val analysis = state.current ?: return
    val suggestions =
        buildList {
            val incompatibleOrDowngrade =
                lastStatus == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ||
                    state.errorDetail.contains("DOWNGRADE", true) ||
                    state.errorDetail.contains("INCOMPATIBLE", true) ||
                    lastStatus == PackageInstaller.STATUS_FAILURE_CONFLICT ||
                    state.errorDetail.contains("UPDATE_INCOMPATIBLE", true)
            if (incompatibleOrDowngrade && analysis.isUpdate) {
                add(
                    SuggestionSpec(R.string.suggestion_uninstall_and_retry, Icons.Outlined.Delete) {
                        actions.uninstallAndRetry(false)
                    },
                )
            }
            if (lastStatus == PackageInstaller.STATUS_FAILURE_ABORTED ||
                state.errorSummary == context.getString(R.string.installer_err_missing_permission)
            ) {
                add(
                    SuggestionSpec(R.string.suggestion_allow_unknown_source, Icons.Outlined.Settings) {
                        actions.allowUnknownSource()
                    },
                )
                add(
                    SuggestionSpec(R.string.retry, Icons.Outlined.Refresh) {
                        actions.retryInstall()
                    },
                )
            }
        }

    if (suggestions.isEmpty()) return
    androidx.compose.foundation.layout.FlowRow(
        modifier = androidx.compose.ui.Modifier.padding(top = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEachIndexed { index, suggestion ->
            var visible by remember { mutableStateOf(false) }
            LaunchedEffect(suggestion.labelRes) {
                staggered(index)
                visible = true
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = visible,
                enter =
                    androidx.compose.animation.fadeIn(
                        animationSpec =
                            androidx.compose.animation.core.tween(
                                durationMillis = 200,
                            ),
                    ) +
                        androidx.compose.animation.slideInVertically { it / 2 },
            ) {
                Chip(
                    selected = true,
                    onClick = suggestion.onClick,
                    label = stringResource(suggestion.labelRes),
                    icon = suggestion.icon,
                )
            }
        }
    }
}

private data class SuggestionSpec(
    val labelRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit,
)

// ---------------------------------------------------------------------------
// Host helpers
// ---------------------------------------------------------------------------

private fun saveConfig(
    context: android.content.Context,
    config: InstallerUiConfig,
) {
    context.getSharedPreferences("installer_prefs", android.content.Context.MODE_PRIVATE)
        .edit()
        .putBoolean("auto_delete", config.autoDelete)
        .putBoolean("display_sdk", config.displaySdk)
        .putBoolean("display_size", config.displaySize)
        .putBoolean("keep_app_data", config.keepAppData)
        .apply()
}

private fun DescribedError.resolveSummary(context: android.content.Context): String =
    messageRes?.let { context.getString(it) } ?: rawMessage
        ?: context.getString(R.string.installer_err_generic)

private fun hasInstallPermission(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        context.packageManager.canRequestPackageInstalls()

private fun openGrantSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openAppInfo(
    context: android.content.Context,
    packageName: String,
) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun canLaunch(
    context: android.content.Context,
    packageName: String,
): Boolean = context.packageManager.getLaunchIntentForPackage(packageName) != null

private fun launchApp(
    context: android.content.Context,
    packageName: String,
) {
    runCatching {
        context.packageManager.getLaunchIntentForPackage(packageName)
            ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

private const val NOTIF_ID = 0x1DBA
private const val NOTIF_CHANNEL = "installer_progress"

private fun ensureChannel(context: android.content.Context, manager: NotificationManager) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        manager.createNotificationChannel(
            NotificationChannel(
                NOTIF_CHANNEL,
                context.getString(R.string.installer_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }
}

private fun postInstallerOngoing(
    context: android.content.Context,
    title: String,
    body: String,
) {
    runCatching {
        val manager = context.getSystemService(NotificationManager::class.java)
        ensureChannel(context, manager)
        val builder =
            NotificationCompat.Builder(context, NOTIF_CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
        manager.notify(NOTIF_ID, builder.build())
    }
}

private fun postInstallerResult(
    context: android.content.Context,
    success: Boolean,
    body: String,
) {
    runCatching {
        val manager = context.getSystemService(NotificationManager::class.java)
        ensureChannel(context, manager)
        manager.cancel(NOTIF_ID)
        val launch =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(
                    context,
                    0,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        val builder =
            NotificationCompat.Builder(context, NOTIF_CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(
                    context.getString(
                        if (success) R.string.installer_notif_success else R.string.installer_notif_failed,
                    ),
                )
                .setContentText(body)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        launch?.let { builder.setContentIntent(it) }
        manager.notify(NOTIF_ID, builder.build())
    }
}
