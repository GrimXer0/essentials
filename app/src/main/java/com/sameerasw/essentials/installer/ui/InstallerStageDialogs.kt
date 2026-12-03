/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerStageDialogs.kt
 * Description: Maps installer UI state to dialog parameters for every stage, mirroring
 * InstallerX Revived's dialogGenerateParams/DialogInnerWidget mapping (dialog/inner package).
 */

package com.sameerasw.essentials.installer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import com.sameerasw.essentials.R
import com.sameerasw.essentials.installer.PackageAnalysis
import com.sameerasw.essentials.installer.UninstallInfo
import kotlin.math.max

/** UI-side install stage identifiers (InstallerX: InstallerStage). */
enum class InstallStage {
    Resolving,
    Preparing,
    Analysing,
    ResolveFailed,
    AnalyseFailed,
    InstallChoice,
    InstallPrepare,
    InstallExtendedMenu,
    InstallPermissionList,
    Installing,
    WaitingUnknownSource,
    InstallSuccess,
    InstallFailed,
    InstallCompleted,
    UninstallReady,
    Uninstalling,
    UninstallSuccess,
    UninstallFailed,
}

/** Persisted display/config toggles (InstallerX: config.autoDelete/displaySdk/displaySize...). */
data class InstallerUiConfig(
    val autoDelete: Boolean = false,
    val displaySdk: Boolean = false,
    val displaySize: Boolean = false,
    val keepAppData: Boolean = false,
)

/** One batch result row (InstallerX: InstallResult). */
data class BatchResult(
    val label: String,
    val packageName: String,
    val success: Boolean,
    val summary: String,
    val detail: String,
)

/** Everything the dialog builders need (InstallerX: InstallerViewUIState). */
data class InstallerUiState(
    val stage: InstallStage,
    val analyses: List<PackageAnalysis> = emptyList(),
    val currentIndex: Int = 0,
    val selected: MutableSet<String> = mutableSetOf(),
    val errorSummary: String = "",
    val errorDetail: String = "",
    val batchResults: List<BatchResult> = emptyList(),
    val uninstallInfo: UninstallInfo? = null,
    val config: InstallerUiConfig = InstallerUiConfig(),
    val progress: Float = -1f,
    val batchCurrent: Int = 1,
    val batchTotal: Int = 1,
    val installingLabel: String? = null,
) {
    val current: PackageAnalysis? get() = analyses.getOrNull(currentIndex)
    val hasMultiple: Boolean get() = analyses.size > 1
}

/** Host actions the dialogs can dispatch (InstallerX: InstallerViewAction). */
data class InstallerActions(
    val close: () -> Unit,
    val install: () -> Unit,
    val retryInstall: () -> Unit,
    val cancelInstall: () -> Unit,
    val moveBackground: () -> Unit,
    val goToChoice: () -> Unit,
    val goToPrepare: () -> Unit,
    val toggleSelection: (String) -> Unit,
    val showExtendedMenu: () -> Unit,
    val showPermissionList: () -> Unit,
    val backToExtendedMenu: () -> Unit,
    val openApp: () -> Unit,
    val openAppInfo: () -> Unit,
    val allowUnknownSource: () -> Unit,
    val toggleConfig: (InstallerUiConfig.() -> InstallerUiConfig) -> Unit,
    val uninstallNow: () -> Unit,
    val uninstallAndRetry: (keepData: Boolean) -> Unit,
    val openDeveloperSettings: () -> Unit,
)

/** The exact InstallerX mapping from stage to dialog parameters. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun stageDialogParams(
    state: InstallerUiState,
    actions: InstallerActions,
    showConfigChips: Boolean,
    toggleConfigChips: () -> Unit,
    canOpen: Boolean,
    suggestions: @Composable () -> Unit,
): DialogParams =
    when (state.stage) {
        InstallStage.Resolving -> DialogParams(
            icon = DialogInnerParams("working", workingIcon),
            title = DialogInnerParams("resolving") { Text(stringResource(R.string.installer_resolving)) },
            buttons = dialogButtons("cancel") {
                listOf(DialogButton(stringResource(R.string.cancel)) { actions.close() })
            },
        )

        InstallStage.Preparing -> DialogParams(
            icon = DialogInnerParams("working", workingIcon),
            title = DialogInnerParams("preparing") { Text(stringResource(R.string.installer_preparing)) },
            text = DialogInnerParams("preparing") {
                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    Text(
                        text = stringResource(R.string.installer_preparing_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    WavyProgress(state.progress)
                }
            },
            buttons = dialogButtons("cancel") {
                listOf(
                    DialogButton(stringResource(R.string.installer_move_to_background)) { actions.moveBackground() },
                    DialogButton(stringResource(R.string.cancel)) { actions.cancelInstall() },
                )
            },
        )

        InstallStage.Analysing -> DialogParams(
            icon = DialogInnerParams("working", workingIcon),
            title = DialogInnerParams("analysing") { Text(stringResource(R.string.installer_analysing)) },
            buttons = dialogButtons("empty") { emptyList() },
        )

        InstallStage.ResolveFailed -> DialogParams(
            icon = DialogInnerParams("error", failedIcon),
            title = DialogInnerParams("resolveFailed") { Text(stringResource(R.string.installer_resolve_failed)) },
            text = DialogInnerParams("resolveFailed") {
                ErrorTextBlock(state.errorSummary, state.errorDetail)
            },
            buttons = dialogButtons("cancel") {
                listOf(DialogButton(stringResource(R.string.cancel)) { actions.close() })
            },
        )

        InstallStage.AnalyseFailed -> DialogParams(
            icon = DialogInnerParams("error", failedIcon),
            title = DialogInnerParams("analyseFailed") { Text(stringResource(R.string.installer_analyse_failed)) },
            text = DialogInnerParams("analyseFailed") {
                ErrorTextBlock(state.errorSummary, state.errorDetail)
            },
            buttons = dialogButtons("cancel") {
                listOf(DialogButton(stringResource(R.string.cancel)) { actions.close() })
            },
        )

        InstallStage.InstallChoice -> choiceDialog(state, actions)

        InstallStage.InstallPrepare -> prepareDialog(state, actions, showConfigChips, toggleConfigChips)

        InstallStage.InstallExtendedMenu -> extendedMenuDialog(state, actions)

        InstallStage.InstallPermissionList -> permissionListDialog(state.current?.permissions.orEmpty(), actions)

        InstallStage.Installing -> installingDialog(state, actions)

        InstallStage.WaitingUnknownSource -> waitingUnknownSourceDialog(actions)

        InstallStage.InstallSuccess -> successDialog(state, actions, canOpen)

        InstallStage.InstallFailed -> failedDialog(state, actions, suggestions)

        InstallStage.InstallCompleted -> completedDialog(state, actions)

        InstallStage.UninstallReady -> uninstallReadyDialog(state, actions, toggleConfigChips)

        InstallStage.Uninstalling -> uninstallingDialog()

        InstallStage.UninstallSuccess -> uninstallSuccessDialog(actions)

        InstallStage.UninstallFailed -> uninstallFailedDialog(state, actions)
    }

// ---------------------------------------------------------------------------
// Progress helper
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WavyProgress(progress: Float) {
    if (progress < 0f) {
        LinearWavyProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            amplitude = 0f,
        )
    } else {
        val animatedProgress by animateFloatAsState(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
            label = "ProgressBarAnimation",
        )
        LinearWavyProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// InstallPrepare — the main "before you install" dialog
// ---------------------------------------------------------------------------

@Composable
private fun prepareDialog(
    state: InstallerUiState,
    actions: InstallerActions,
    showConfigChips: Boolean,
    toggleConfigChips: () -> Unit,
): DialogParams {
    val analysis = state.current
        ?: return DialogParams(
            icon = DialogInnerParams("error", failedIcon),
            title = DialogInnerParams("prepare") { Text(stringResource(R.string.installer_prepare_install)) },
            text = DialogInnerParams("prepareEmpty") {
                Text(stringResource(R.string.installer_prepare_empty))
            },
            buttons = dialogButtons("cancel") {
                listOf(
                    DialogButton(stringResource(R.string.installer_previous)) { actions.goToChoice() },
                    DialogButton(stringResource(R.string.cancel)) { actions.close() },
                )
            },
        )

    val notices = buildInstallNotices(analysis)
    val sdkIncompatible = analysis.isIncompatibleSdk

    return DialogParams(
        icon = DialogInnerParams("info") { AppIconHeader(analysis.icon) },
        title = DialogInnerParams("info") {
            AppTitleLine(
                label = analysis.label,
                showExtra = true,
                extraIconRes = R.drawable.rounded_android_24,
                onExtraClick = toggleConfigChips,
            )
        },
        subtitle = DialogInnerParams("info") {
            InstallSubtitle(
                analysis = analysis,
                displaySdk = state.config.displaySdk,
                displaySize = state.config.displaySize,
            )
        },
        text = DialogInnerParams("prepare") {
            Column {
                InstallInfoChipGroup(notices = notices)
                AnimatedVisibility(visible = showConfigChips) {
                    FlowRow(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        Chip(
                            selected = state.config.autoDelete,
                            onClick = { actions.toggleConfig { copy(autoDelete = !autoDelete) } },
                            label = stringResource(R.string.config_auto_delete),
                            iconRes = R.drawable.rounded_delete_24,
                        )
                        Chip(
                            selected = state.config.displaySdk,
                            onClick = { actions.toggleConfig { copy(displaySdk = !displaySdk) } },
                            label = stringResource(R.string.config_display_sdk),
                            iconRes = R.drawable.rounded_info_24,
                        )
                        Chip(
                            selected = state.config.displaySize,
                            onClick = { actions.toggleConfig { copy(displaySize = !displaySize) } },
                            label = stringResource(R.string.config_display_size),
                            iconRes = R.drawable.rounded_bolt_24,
                        )
                    }
                }
                if (sdkIncompatible) {
                    WarningTextBlock(
                        listOf(stringResource(R.string.installer_splits_invalid_tip)),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        buttons = dialogButtons("prepare") {
            buildList {
                if (state.hasMultiple) {
                    add(
                        DialogButton(stringResource(R.string.install_choice)) { actions.goToChoice() },
                    )
                }
                if (!sdkIncompatible) {
                    add(
                        DialogButton(stringResource(R.string.install)) { actions.install() },
                    )
                }
                add(
                    DialogButton(stringResource(R.string.installer_extended_menu)) { actions.showExtendedMenu() },
                )
                add(
                    DialogButton(stringResource(R.string.cancel)) { actions.close() },
                )
            }
        },
    )
}

// ---------------------------------------------------------------------------
// Installing
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun installingDialog(
    state: InstallerUiState,
    actions: InstallerActions,
): DialogParams {
    val analysis = state.current
    return DialogParams(
        icon = DialogInnerParams("info") { AppIconHeader(analysis?.icon) },
        title = DialogInnerParams("info") {
            AppTitleLine(analysis?.label ?: "", showExtra = false, extraIconRes = null, onExtraClick = {})
        },
        subtitle =
            if (analysis != null) {
                DialogInnerParams("info") {
                    InstallSubtitle(analysis, displaySdk = false, displaySize = false)
                }
            } else {
                DialogInnerParams("none")
            },
        text = DialogInnerParams("installing") {
            Column {
                val statusText =
                    if (state.batchTotal > 1) {
                        stringResource(
                            R.string.installing_progress_text,
                            state.installingLabel ?: "?",
                            state.batchCurrent,
                            state.batchTotal,
                        )
                    } else {
                        stringResource(
                            if (state.progress in 0f..0.999f) R.string.installer_writing else R.string.installer_installing,
                        )
                    }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                )
                val determinate = state.progress.takeIf { it > 0f && (state.batchTotal > 1 || it < 1f) }
                WavyProgress(determinate ?: -1f)
            }
        },
        buttons = dialogButtons("background") {
            listOf(
                DialogButton(stringResource(R.string.installer_move_to_background)) { actions.moveBackground() },
            )
        },
    )
}

// ---------------------------------------------------------------------------
// Success / Failed / Completed
// ---------------------------------------------------------------------------

@Composable
private fun successDialog(
    state: InstallerUiState,
    actions: InstallerActions,
    canOpen: Boolean,
): DialogParams {
    val analysis = state.current
    return DialogParams(
        icon = DialogInnerParams("info") { AppIconHeader(analysis?.icon) },
        title = DialogInnerParams("info") {
            AppTitleLine(
                label = analysis?.label ?: "",
                showExtra = true,
                extraIconRes = R.drawable.rounded_android_24,
                onExtraClick = { actions.openAppInfo() },
            )
        },
        subtitle =
            if (analysis != null) {
                DialogInnerParams("info") {
                    InstallSubtitle(analysis, displaySdk = false, displaySize = false)
                }
            } else {
                DialogInnerParams("none")
            },
        text = DialogInnerParams("success") {
            Text(
                text = stringResource(R.string.installer_install_success),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        buttons = dialogButtons("success") {
            buildList {
                if (canOpen) {
                    add(DialogButton(stringResource(R.string.open)) { actions.openApp() })
                }
                add(DialogButton(stringResource(R.string.installer_finish)) { actions.close() })
            }
        },
    )
}

@Composable
private fun failedDialog(
    state: InstallerUiState,
    actions: InstallerActions,
    suggestions: @Composable () -> Unit,
): DialogParams {
    val analysis = state.current
    return DialogParams(
        icon = DialogInnerParams("info") { AppIconHeader(analysis?.icon) },
        title = DialogInnerParams("info") {
            AppTitleLine(analysis?.label ?: "", showExtra = false, extraIconRes = null, onExtraClick = {})
        },
        subtitle =
            if (analysis != null) {
                DialogInnerParams("info") {
                    InstallSubtitle(analysis, displaySdk = false, displaySize = false)
                }
            } else {
                DialogInnerParams("none")
            },
        text = DialogInnerParams("failed") {
            ErrorTextBlock(
                summary = state.errorSummary,
                detail = state.errorDetail,
                suggestions = suggestions,
            )
        },
        buttons = dialogButtons("failed") {
            listOf(DialogButton(stringResource(R.string.installer_close)) { actions.close() })
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun completedDialog(
    state: InstallerUiState,
    actions: InstallerActions,
): DialogParams = DialogParams(
    title = DialogInnerParams("completed") { Text(stringResource(R.string.installer_install_complete)) },
    subtitle = DialogInnerParams("completed") {
        val ok = state.batchResults.count { it.success }
        Text(
            stringResource(
                R.string.installer_completed_subtitle,
                ok.toString(),
                (state.batchResults.size - ok).toString(),
            ),
        )
    },
    content = DialogInnerParams("completed") {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(max = 325.dp),
        ) {
            item { Spacer(modifier = Modifier.size(1.dp)) }
            itemsIndexed(state.batchResults) { _, result ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(result.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(result.packageName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.alpha(0.7f))
                        Spacer(modifier = Modifier.height(12.dp))
                        if (result.success) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DoneAll,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = stringResource(R.string.installer_install_success),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        } else {
                            ErrorTextBlock(result.summary, result.detail)
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.size(1.dp)) }
        }
    },
    buttons = dialogButtons("completed") {
        listOf(DialogButton(stringResource(R.string.installer_finish)) { actions.close() })
    },
)

// ---------------------------------------------------------------------------
// Choice / Extended menu / Permission list
// ---------------------------------------------------------------------------

@Composable
private fun choiceDialog(
    state: InstallerUiState,
    actions: InstallerActions,
): DialogParams = DialogParams(
    title = DialogInnerParams("choice") { Text(stringResource(R.string.install_choice)) },
    content = DialogInnerParams("choice") {
        val multiVersionPackages =
            state.analyses.groupingBy { it.packageName }
                .eachCount()
                .filter { (_, count) -> count > 1 }
                .keys
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(max = 325.dp),
        ) {
            itemsIndexed(state.analyses) { _, analysis ->
                AnalysisSelectionCard(
                    analysis = analysis,
                    selected = state.selected.contains(analysis.packageName + analysis.fileName),
                    multiVersion = multiVersionPackages.contains(analysis.packageName),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { actions.toggleSelection(analysis.packageName + analysis.fileName) },
                )
            }
        }
    },
    buttons = dialogButtons("choice") {
        val selectedAny = state.selected.isNotEmpty()
        listOf(
            DialogButton(stringResource(R.string.installer_next), enabled = selectedAny) { actions.goToPrepare() },
            DialogButton(stringResource(R.string.cancel)) { actions.close() },
        )
    },
)

@Composable
private fun extendedMenuDialog(
    state: InstallerUiState,
    actions: InstallerActions,
): DialogParams = DialogParams(
    title = DialogInnerParams("menu") { Text(stringResource(R.string.installer_extended_menu)) },
    content = DialogInnerParams("menu") {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier =
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(max = 325.dp)
                    .verticalScroll(rememberScrollState()),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = { actions.showPermissionList() },
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PrivacyTip,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.installer_permission_list),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.installer_permission_list_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    },
    buttons = dialogButtons("menu") {
        listOf(
            DialogButton(stringResource(R.string.installer_next)) { actions.goToPrepare() },
            DialogButton(stringResource(R.string.cancel)) { actions.close() },
        )
    },
)

@Composable
private fun permissionListDialog(
    permissionEntries: List<com.sameerasw.essentials.installer.PermissionEntry>,
    actions: InstallerActions,
): DialogParams = DialogParams(
    icon = DialogInnerParams("permIcon") { permissionIcon() },
    title = DialogInnerParams("perms") { Text(stringResource(R.string.installer_permission_list)) },
    content = DialogInnerParams("perms") {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .padding(horizontal = 16.dp)
                    .heightIn(max = 400.dp),
        ) {
            itemsIndexed(permissionEntries) { _, permission ->
                PermissionCard(permission)
            }
            item { Spacer(modifier = Modifier.size(1.dp)) }
        }
    },
    buttons = dialogButtons("perms") {
        listOf(DialogButton(stringResource(R.string.installer_previous)) { actions.backToExtendedMenu() })
    },
)

// ---------------------------------------------------------------------------
// Waiting unknown source
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun waitingUnknownSourceDialog(actions: InstallerActions): DialogParams = DialogParams(
    icon = DialogInnerParams("working", workingIcon),
    title = DialogInnerParams("unknown") { Text(stringResource(R.string.installer_waiting_unknown_source)) },
    text = DialogInnerParams("unknown") {
        Column(modifier = Modifier.padding(bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.installer_waiting_unknown_source_desc),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            LinearWavyProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                amplitude = 0f,
            )
        }
    },
    buttons = dialogButtons("unknown") {
        listOf(
            DialogButton(stringResource(R.string.suggestion_allow_unknown_source)) { actions.allowUnknownSource() },
            DialogButton(stringResource(R.string.cancel)) { actions.cancelInstall() },
        )
    },
)

// ---------------------------------------------------------------------------
// Uninstall chain
// ---------------------------------------------------------------------------

@Composable
private fun uninstallReadyDialog(
    state: InstallerUiState,
    actions: InstallerActions,
    toggleConfigChips: () -> Unit,
): DialogParams {
    val info = state.uninstallInfo
    return DialogParams(
        icon = DialogInnerParams("uninstallInfo") { AppIconHeader(info?.icon) },
        title = DialogInnerParams("uninstallInfo") {
            AppTitleLine(
                label = info?.label ?: state.uninstallInfo?.packageName ?: "",
                showExtra = true,
                extraIconRes = R.drawable.rounded_settings_motion_mode_24,
                onExtraClick = toggleConfigChips,
            )
        },
        subtitle = DialogInnerParams("uninstallInfo") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.installer_package_name, info?.packageName ?: ""),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.basicMarquee(),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text =
                        stringResource(
                            R.string.installer_version,
                            info?.versionName ?: "N/A",
                            info?.versionCode?.toString() ?: "N/A",
                        ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.basicMarquee(),
                )
            }
        },
        text = DialogInnerParams("uninstallReady") {
            AnimatedVisibility(visible = state.config.keepAppData || state.stage == InstallStage.UninstallReady) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Chip(
                        selected = state.config.keepAppData,
                        onClick = { actions.toggleConfig { copy(keepAppData = !keepAppData) } },
                        label = stringResource(R.string.uninstall_keep_data),
                        iconRes = R.drawable.rounded_save_24,
                    )
                }
            }
        },
        buttons = dialogButtons("uninstallReady") {
            listOf(
                DialogButton(stringResource(R.string.uninstall_string)) { actions.uninstallNow() },
                DialogButton(stringResource(R.string.cancel)) { actions.close() },
            )
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun uninstallingDialog(): DialogParams = DialogParams(
    title = DialogInnerParams("uninstalling") { Text(stringResource(R.string.uninstall_progress_text)) },
    text = DialogInnerParams("uninstalling") {
        Column {
            Text(
                text = stringResource(R.string.uninstall_progress_text),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
            LinearWavyProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                amplitude = 0f,
            )
        }
    },
    buttons = dialogButtons("empty") { emptyList() },
)

@Composable
private fun uninstallSuccessDialog(actions: InstallerActions): DialogParams = DialogParams(
    title = DialogInnerParams("uninstallSuccess") { Text(stringResource(R.string.uninstall_success_message)) },
    text = DialogInnerParams("uninstallSuccess") {
        Text(
            text = stringResource(R.string.uninstall_success_message),
            textAlign = TextAlign.Center,
        )
    },
    buttons = dialogButtons("uninstallSuccess") {
        listOf(DialogButton(stringResource(R.string.installer_finish)) { actions.close() })
    },
)

@Composable
private fun uninstallFailedDialog(
    state: InstallerUiState,
    actions: InstallerActions,
): DialogParams = DialogParams(
    icon = DialogInnerParams("error", failedIcon),
    title = DialogInnerParams("uninstallFailed") { Text(stringResource(R.string.uninstall_failed_message)) },
    text = DialogInnerParams("uninstallFailed") {
        ErrorTextBlock(state.errorSummary, state.errorDetail)
    },
    buttons = dialogButtons("uninstallFailed") {
        listOf(DialogButton(stringResource(R.string.installer_close)) { actions.close() })
    },
)
