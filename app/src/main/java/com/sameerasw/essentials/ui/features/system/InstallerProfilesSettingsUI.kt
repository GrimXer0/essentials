/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerProfilesSettingsUI.kt
 * Description: Profiles sub-page for the built-in package installer (ported from InstallerX
 * Revived's config/profiles pages): a list of install profiles with edit/delete and an
 * add/editor bottom sheet with scope selection via the shared AppSelectionSheet.
 */

package com.sameerasw.essentials.ui.features.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.domain.model.AppSelection
import com.sameerasw.essentials.installer.InstallerProfile
import com.sameerasw.essentials.installer.InstallerProfileStore
import com.sameerasw.essentials.installer.ProfileInstallMode
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.cards.FeatureCard
import com.sameerasw.essentials.ui.core.cards.IconToggleItem
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.ui.core.sheets.AppSelectionSheet
import com.sameerasw.essentials.ui.core.sheets.EssentialsBottomSheet
import com.sameerasw.essentials.ui.features.display.sheets.IslandModeDropdownItem
import androidx.compose.foundation.layout.Spacer
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sameerasw.essentials.installer.PrivilegedInstaller
import com.sameerasw.essentials.installer.ui.CapsuleTag
import com.sameerasw.essentials.utils.HapticUtil
import com.sameerasw.essentials.utils.ShellUtils
import com.sameerasw.essentials.utils.ShizukuUtils

@Composable
fun InstallerProfilesSettingsUI(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current

    var profiles by remember { mutableStateOf(InstallerProfileStore.loadAll(context)) }
    var editing by remember { mutableStateOf<InstallerProfile?>(null) }
    var deleting by remember { mutableStateOf<InstallerProfile?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            profiles.forEach { profile ->
                FeatureCard(
                    title =
                        if (profile.name.isNotBlank()) {
                            profile.name
                        } else {
                            stringResource(R.string.installer_profile_default)
                        },
                    description =
                        listOfNotNull(
                            profile.description.ifBlank { null },
                            if (profile.scopes.isEmpty()) {
                                if (profile.isDefault) {
                                    stringResource(R.string.installer_profile_scope_default)
                                } else {
                                    stringResource(R.string.installer_profile_scope_none)
                                }
                            } else {
                                pluralStringResource(
                                    R.plurals.installer_profile_scope_count,
                                    profile.scopes.size,
                                    profile.scopes.size,
                                )
                            },
                        ).joinToString(" · "),
                    iconRes = R.drawable.rounded_archive_24,
                    isEnabled = true,
                    showToggle = false,
                    onToggle = {},
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        editing = profile
                    },
                    customTrailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (profile.isDefault) {
                                CapsuleTag(text = stringResource(R.string.installer_profile_tag_default))
                            } else if (profile.scopes.isEmpty()) {
                                CapsuleTag(
                                    text = stringResource(R.string.installer_profile_tag_inactive),
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            } else {
                                CapsuleTag(
                                    text =
                                        when (profile.installMode) {
                                            ProfileInstallMode.CONFIRM ->
                                                stringResource(R.string.installer_profile_mode_confirm)
                                            ProfileInstallMode.AUTO ->
                                                stringResource(R.string.installer_profile_mode_auto)
                                            ProfileInstallMode.BACKGROUND ->
                                                stringResource(R.string.installer_profile_mode_background)
                                        },
                                )
                            }
                            if (!profile.isDefault) {
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        deleting = profile
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.rounded_delete_24),
                                        contentDescription = stringResource(R.string.action_delete),
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }

        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            IconToggleItem(
                iconRes = R.drawable.rounded_add_24,
                title = stringResource(R.string.installer_profile_add),
                showToggle = false,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    editing = InstallerProfileStore.createDraft()
                },
            )
        }
    }

    editing?.let { profile ->
        InstallerProfileEditorSheet(
            profile = profile,
            onDismiss = {
                editing = null
                profiles = InstallerProfileStore.loadAll(context)
            },
        )
    }

    deleting?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { TranslatableText(R.string.installer_profile_delete_title) },
            text = {
                Text(
                    text =
                        if (profile.name.isNotBlank()) {
                            profile.name
                        } else {
                            stringResource(R.string.installer_profile_default)
                        },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        InstallerProfileStore.delete(context, profile.id)
                        profiles = InstallerProfileStore.loadAll(context)
                        deleting = null
                    },
                ) {
                    TranslatableText(R.string.action_delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    TranslatableText(R.string.cancel)
                }
            },
        )
    }
}

@Composable
private fun InstallerProfileEditorSheet(
    profile: InstallerProfile,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current

    var draft by remember { mutableStateOf(profile) }
    var showScopeSheet by remember { mutableStateOf(false) }

    EssentialsBottomSheet(
        onDismissRequest = onDismiss,
        scrollState = rememberScrollState(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_badge_24),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                TranslatableText(
                    stringResId = R.string.installer_profile_edit_title,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            OutlinedTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it) },
                label = { TranslatableText(R.string.installer_profile_name) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = { draft = draft.copy(description = it) },
                label = { TranslatableText(R.string.installer_profile_description) },
                modifier = Modifier.fillMaxWidth(),
            )

            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                val modeOptions =
                    listOf(
                        ProfileInstallMode.CONFIRM.name to stringResource(R.string.installer_profile_mode_confirm),
                        ProfileInstallMode.AUTO.name to stringResource(R.string.installer_profile_mode_auto),
                        ProfileInstallMode.BACKGROUND.name to stringResource(R.string.installer_profile_mode_background),
                    )
                IslandModeDropdownItem(
                    iconRes = R.drawable.rounded_play_arrow_24,
                    title = stringResource(R.string.installer_profile_mode),
                    selected = draft.installMode.name,
                    options = modeOptions,
                    onSelected = { value ->
                        ProfileInstallMode.entries
                            .firstOrNull { it.name == value }
                            ?.let { draft = draft.copy(installMode = it) }
                    },
                )
            }

            if (!draft.isDefault) {
                RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                    IconToggleItem(
                        iconRes = R.drawable.rounded_apps_24,
                        title = stringResource(R.string.installer_profile_scope),
                        description =
                            if (draft.scopes.isEmpty()) {
                                stringResource(R.string.installer_profile_scope_hint)
                            } else {
                                pluralStringResource(
                                    R.plurals.installer_profile_scope_count,
                                    draft.scopes.size,
                                    draft.scopes.size,
                                )
                            },
                        showToggle = false,
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            showScopeSheet = true
                        },
                    )
                }
            }

            // Privileged engine section (Shizuku / Shevery / root).
            var privAvailable by remember { mutableStateOf(PrivilegedInstaller.isAvailable(context)) }
            var privInstalled by remember { mutableStateOf(runCatching { ShellUtils.isAvailable(context) }.getOrDefault(false)) }
            LifecycleResumeEffect(Unit) {
                privAvailable = PrivilegedInstaller.isAvailable(context)
                privInstalled = runCatching { ShellUtils.isAvailable(context) }.getOrDefault(false)
                onPauseOrDispose {}
            }

            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_shield_lock_24,
                    title = stringResource(R.string.installer_priv_title),
                    description =
                        stringResource(
                            when {
                                privAvailable -> R.string.installer_priv_status_ready
                                privInstalled -> R.string.installer_priv_status_permission
                                else -> R.string.installer_priv_status_none
                            },
                            PrivilegedInstaller.providerName(context),
                        ),
                    showToggle = false,
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        if (!privAvailable && privInstalled) {
                            ShizukuUtils.requestPermission()
                        }
                        privAvailable = PrivilegedInstaller.isAvailable(context)
                    },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_bolt_24,
                    title = stringResource(R.string.installer_priv_mode),
                    isChecked = draft.usePrivileged,
                    enabled = privInstalled,
                    onCheckedChange = { draft = draft.copy(usePrivileged = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_checklist_24,
                    title = stringResource(R.string.installer_priv_grant_all),
                    isChecked = draft.grantAllPermissions,
                    enabled = privAvailable && draft.usePrivileged,
                    onCheckedChange = { draft = draft.copy(grantAllPermissions = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_swap_vert_24,
                    title = stringResource(R.string.installer_priv_downgrade),
                    isChecked = draft.forceDowngrade,
                    enabled = privAvailable && draft.usePrivileged,
                    onCheckedChange = { draft = draft.copy(forceDowngrade = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_code_24,
                    title = stringResource(R.string.installer_priv_low_sdk),
                    isChecked = draft.bypassLowTargetSdk,
                    enabled = privAvailable && draft.usePrivileged,
                    onCheckedChange = { draft = draft.copy(bypassLowTargetSdk = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_group_24,
                    title = stringResource(R.string.installer_priv_all_users),
                    isChecked = draft.allUsers,
                    enabled = privAvailable && draft.usePrivileged,
                    onCheckedChange = { draft = draft.copy(allUsers = it) },
                )
            }

            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_delete_24,
                    title = stringResource(R.string.config_auto_delete),
                    isChecked = draft.autoDelete,
                    onCheckedChange = { draft = draft.copy(autoDelete = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_info_24,
                    title = stringResource(R.string.config_display_sdk),
                    isChecked = draft.displaySdk,
                    onCheckedChange = { draft = draft.copy(displaySdk = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_bolt_24,
                    title = stringResource(R.string.config_display_size),
                    isChecked = draft.displaySize,
                    onCheckedChange = { draft = draft.copy(displaySize = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_checklist_24,
                    title = stringResource(R.string.installer_profile_select_all),
                    isChecked = draft.selectAllApps,
                    onCheckedChange = { draft = draft.copy(selectAllApps = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_security_24,
                    title = stringResource(R.string.installer_profile_block_sig),
                    isChecked = draft.blockSignatureMismatch,
                    onCheckedChange = { draft = draft.copy(blockSignatureMismatch = it) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_shield_lock_24,
                    title = stringResource(R.string.installer_profile_biometric),
                    isChecked = draft.requireBiometric,
                    onCheckedChange = { draft = draft.copy(requireBiometric = it) },
                )
            }

            Button(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    InstallerProfileStore.upsert(context, draft)
                    onDismiss()
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                shape = CircleShape,
            ) {
                TranslatableText(R.string.action_save)
            }
        }
    }

    if (showScopeSheet) {
        AppSelectionSheet(
            onDismissRequest = { showScopeSheet = false },
            title = stringResource(R.string.installer_profile_scope),
            onLoadApps = { _ -> draft.scopes.map { AppSelection(it, true) } },
            onSaveApps = { _, apps ->
                draft = draft.copy(scopes = apps.filter { it.isEnabled }.map { it.packageName })
            },
        )
    }
}
