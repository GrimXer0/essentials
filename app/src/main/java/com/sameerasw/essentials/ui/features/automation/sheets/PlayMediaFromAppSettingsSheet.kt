/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Automation
 * File: PlayMediaFromAppSettingsSheet.kt
 * Description: UI bottom sheet for configuring the Play Media From App automation action.
 */

package com.sameerasw.essentials.ui.core.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.domain.diy.Action
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.cards.IconToggleItem
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.utils.HapticUtil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayMediaFromAppSettingsSheet(
    initialAction: Action.PlayMediaFromApp,
    onDismiss: () -> Unit,
    onSave: (Action.PlayMediaFromApp) -> Unit,
) {
    val view = LocalView.current
    var packageName by remember { mutableStateOf(initialAction.packageName) }
    var appName by remember { mutableStateOf(initialAction.appName) }
    var launchIfInactive by remember { mutableStateOf(initialAction.launchIfInactive) }
    var showAppPicker by remember { mutableStateOf(false) }

    EssentialsBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TranslatableText(
                stringResId = R.string.diy_action_play_media_from_app,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            TranslatableText(
                stringResId = R.string.diy_play_media_from_app_hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_apps_24,
                    title = stringResource(R.string.diy_play_media_select_app),
                    description =
                        appName.ifBlank {
                            packageName.ifBlank { stringResource(R.string.diy_play_media_no_app_selected) }
                        },
                    showToggle = false,
                    onClick = { showAppPicker = true },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_open_in_new_24,
                    title = stringResource(R.string.diy_play_media_launch_if_inactive),
                    description = stringResource(R.string.diy_play_media_launch_if_inactive_desc),
                    isChecked = launchIfInactive,
                    onCheckedChange = { launchIfInactive = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceBright,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.rounded_close_24),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    TranslatableText(R.string.action_cancel)
                }

                Button(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onSave(
                            Action.PlayMediaFromApp(
                                packageName = packageName.trim(),
                                appName = appName.trim(),
                                launchIfInactive = launchIfInactive,
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = packageName.isNotBlank(),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.rounded_check_24),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    TranslatableText(R.string.action_save)
                }
            }
        }
    }

    if (showAppPicker) {
        SingleAppSelectionSheet(
            onDismissRequest = { showAppPicker = false },
            onAppSelected = { app ->
                packageName = app.packageName
                appName = app.appName
                showAppPicker = false
            },
        )
    }
}
