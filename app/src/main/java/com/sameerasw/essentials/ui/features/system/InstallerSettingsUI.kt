/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - System
 * File: InstallerSettingsUI.kt
 * Description: Settings page for the built-in package installer (enable toggle, unknown-sources
 * grant shortcut and usage notes), styled after the Island/Pie sub-pages.
 */

package com.sameerasw.essentials.ui.features.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.cards.IconToggleItem
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.ui.modifiers.highlight
import com.sameerasw.essentials.viewmodels.MainViewModel

const val INSTALLER_FEATURE_ID = "Package Installer"

@Composable
fun InstallerSettingsUI(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    highlightSetting: String? = null,
) {
    val context = LocalContext.current
    val installerEnabled by viewModel.isInstallerEnabled

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(16.dp)
                .highlight("installer_enable", highlightSetting),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TranslatableText(
            stringResId = R.string.installer_section_setup,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        RoundedCardContainer(spacing = 2.dp) {
            IconToggleItem(
                iconRes = R.drawable.rounded_archive_24,
                title = stringResource(R.string.installer_enable_title),
                isChecked = installerEnabled,
                onCheckedChange = { enabled ->
                    viewModel.setInstallerEnabled(context, enabled)
                },
            )
        }

        if (installerEnabled) {
            TranslatableText(
                stringResId = R.string.installer_profile_title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            InstallerProfilesSettingsUI()
        }
    }
}

