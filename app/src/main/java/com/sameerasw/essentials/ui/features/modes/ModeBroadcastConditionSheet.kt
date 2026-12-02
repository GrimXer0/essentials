/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Modes
 * File: ModeBroadcastConditionSheet.kt
 * Description: Bottom sheet for configuring a Broadcast Intent condition on a Mode (Turn On and optional Turn Off intents).
 */

package com.sameerasw.essentials.ui.features.modes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.domain.modes.ModeCondition
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.sheets.EssentialsBottomSheet
import com.sameerasw.essentials.utils.HapticUtil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeBroadcastConditionSheet(
    initialCondition: ModeCondition.BroadcastIntent,
    onDismiss: () -> Unit,
    onSave: (ModeCondition.BroadcastIntent) -> Unit,
) {
    val view = LocalView.current
    var onAction by remember { mutableStateOf(initialCondition.onAction) }
    var onExtraKey by remember { mutableStateOf(initialCondition.onExtraKey) }
    var onExtraValue by remember { mutableStateOf(initialCondition.onExtraValue) }
    var offAction by remember { mutableStateOf(initialCondition.offAction) }
    var offExtraKey by remember { mutableStateOf(initialCondition.offExtraKey) }
    var offExtraValue by remember { mutableStateOf(initialCondition.offExtraValue) }
    val canSave = onAction.isNotBlank()

    EssentialsBottomSheet(
        onDismissRequest = onDismiss,
        scrollState = rememberScrollState(),
    ) {
        Column(
            modifier =
                Modifier
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TranslatableText(
                stringResId = R.string.diy_trigger_broadcast_intent,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            TranslatableText(
                stringResId = R.string.mode_broadcast_condition_hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            TranslatableText(
                stringResId = R.string.mode_broadcast_turn_on_header,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            MonoTextField(
                value = onAction,
                onValueChange = { onAction = it },
                labelRes = R.string.diy_broadcast_trigger_action,
                placeholderRes = R.string.diy_broadcast_trigger_action_placeholder,
            )
            MonoTextField(
                value = onExtraKey,
                onValueChange = { onExtraKey = it },
                labelRes = R.string.diy_broadcast_trigger_extra_key,
            )
            MonoTextField(
                value = onExtraValue,
                onValueChange = { onExtraValue = it },
                labelRes = R.string.diy_broadcast_trigger_extra_value,
                enabled = onExtraKey.isNotBlank(),
            )

            TranslatableText(
                stringResId = R.string.mode_broadcast_turn_off_header,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
            MonoTextField(
                value = offAction,
                onValueChange = { offAction = it },
                labelRes = R.string.mode_broadcast_off_action,
                placeholderRes = R.string.mode_broadcast_off_action_placeholder,
            )
            MonoTextField(
                value = offExtraKey,
                onValueChange = { offExtraKey = it },
                labelRes = R.string.diy_broadcast_trigger_extra_key,
            )
            MonoTextField(
                value = offExtraValue,
                onValueChange = { offExtraValue = it },
                labelRes = R.string.diy_broadcast_trigger_extra_value,
                enabled = offExtraKey.isNotBlank() || onExtraKey.isNotBlank(),
            )

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                        val trimmedOnKey = onExtraKey.trim()
                        val trimmedOffKey = offExtraKey.trim()
                        onSave(
                            ModeCondition.BroadcastIntent(
                                onAction = onAction.trim(),
                                onExtraKey = trimmedOnKey,
                                onExtraValue = if (trimmedOnKey.isNotEmpty()) onExtraValue.trim() else "",
                                offAction = offAction.trim(),
                                offExtraKey = trimmedOffKey,
                                offExtraValue = if (trimmedOffKey.isNotEmpty() || trimmedOnKey.isNotEmpty()) offExtraValue.trim() else "",
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = canSave,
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
}

@Composable
private fun MonoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    labelRes: Int,
    placeholderRes: Int? = null,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { TranslatableText(labelRes) },
        placeholder =
            placeholderRes?.let { res ->
                { Text(stringResource(res), fontFamily = FontFamily.Monospace) }
            },
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFamily = FontFamily.Monospace)),
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
            ),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}
