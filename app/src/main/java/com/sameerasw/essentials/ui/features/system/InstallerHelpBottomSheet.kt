/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - System
 * File: InstallerHelpBottomSheet.kt
 * Description: "What is this" guidance sheet for the built-in package installer, styled after
 * the shared help sheets (header + explanation cards) and shown from the feature toolbar.
 */

package com.sameerasw.essentials.ui.features.system

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.ui.core.sheets.EssentialsBottomSheet
import com.sameerasw.essentials.ui.core.sheets.HelpSheetTracker

/** Explains every package installer setting, shown by the "What is this" toolbar button. */
@Composable
fun InstallerHelpBottomSheet(onDismissRequest: () -> Unit) {
    HelpSheetTracker.TrackOpen()

    EssentialsBottomSheet(
        onDismissRequest = onDismissRequest,
        scrollState = rememberScrollState(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.rounded_archive_24),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                TranslatableText(
                    stringResId = R.string.installer_help_title,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            // Overview
            RoundedCardContainer(containerColor = MaterialTheme.colorScheme.surfaceBright) {
                Column(modifier = Modifier.padding(16.dp)) {
                    TranslatableText(
                        stringResId = R.string.installer_help_description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            HelpRow(
                iconRes = R.drawable.rounded_archive_24,
                titleRes = R.string.installer_enable_title,
                bodyRes = R.string.installer_help_enable_desc,
            )
            HelpRow(
                iconRes = R.drawable.rounded_shield_24,
                titleRes = R.string.installer_grant_title,
                bodyRes = R.string.installer_grant_desc,
            )
            HelpRow(
                iconRes = R.drawable.rounded_apps_24,
                titleRes = R.string.installer_default_title,
                bodyRes = R.string.installer_default_desc,
            )
            HelpRow(
                iconRes = R.drawable.rounded_info_24,
                titleRes = R.string.installer_how_title,
                bodyRes = R.string.installer_how_desc,
            )
            HelpRow(
                iconRes = R.drawable.rounded_shield_filled_24,
                titleRes = R.string.installer_review_title,
                bodyRes = R.string.installer_review_desc,
            )
            HelpRow(
                iconRes = R.drawable.rounded_badge_24,
                titleRes = R.string.installer_profile_title,
                bodyRes = R.string.installer_help_profiles_desc,
            )
            HelpRow(
                iconRes = R.drawable.rounded_shield_lock_24,
                titleRes = R.string.installer_priv_title,
                bodyRes = R.string.installer_help_privileged_desc,
            )
        }
    }
}

@Composable
private fun HelpRow(
    iconRes: Int,
    titleRes: Int,
    bodyRes: Int,
) {
    RoundedCardContainer(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier =
                    Modifier
                        .size(22.dp)
                        .padding(top = 2.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TranslatableText(
                    stringResId = titleRes,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TranslatableText(
                    stringResId = bodyRes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
