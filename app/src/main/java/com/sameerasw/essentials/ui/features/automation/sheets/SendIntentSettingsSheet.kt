/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Feature - Automation
 * File: SendIntentSettingsSheet.kt
 * Description: UI bottom sheet for configuring the Send Intent automation action.
 */

package com.sameerasw.essentials.ui.core.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.sameerasw.essentials.domain.diy.Action
import com.sameerasw.essentials.translation.TranslatableText
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.utils.HapticUtil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendIntentSettingsSheet(
    initialAction: Action.SendIntent,
    onDismiss: () -> Unit,
    onSave: (Action.SendIntent) -> Unit,
) {
    val view = LocalView.current
    var action by remember { mutableStateOf(initialAction.action) }
    var target by remember { mutableStateOf(initialAction.target) }
    var packageName by remember { mutableStateOf(initialAction.packageName) }
    var className by remember { mutableStateOf(initialAction.className) }
    var dataUri by remember { mutableStateOf(initialAction.dataUri) }
    var label by remember { mutableStateOf(initialAction.label) }
    val extras =
        remember {
            mutableStateListOf<Action.IntentExtra>().apply {
                addAll(initialAction.extras)
            }
        }
    val canSave = action.isNotBlank() || (packageName.isNotBlank() && className.isNotBlank())

    EssentialsBottomSheet(
        onDismissRequest = onDismiss,
        scrollState = rememberScrollState(),
    ) {
        Column(
            modifier =
                Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TranslatableText(
                stringResId = R.string.diy_action_send_intent,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            TranslatableText(
                stringResId = R.string.diy_send_intent_hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val targets =
                    listOf(
                        Action.IntentTarget.BROADCAST to R.string.diy_send_intent_target_broadcast,
                        Action.IntentTarget.ACTIVITY to R.string.diy_send_intent_target_activity,
                        Action.IntentTarget.SERVICE to R.string.diy_send_intent_target_service,
                    )
                targets.forEach { (option, titleRes) ->
                    FilterChip(
                        selected = target == option,
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            target = option
                        },
                        label = { TranslatableText(titleRes) },
                    )
                }
            }

            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                IntentField(
                    value = action,
                    onValueChange = { action = it },
                    label = stringResource(R.string.diy_broadcast_trigger_action),
                    placeholder = stringResource(R.string.diy_broadcast_trigger_action_placeholder),
                    monospace = true,
                )
                IntentField(
                    value = packageName,
                    onValueChange = { packageName = it },
                    label = stringResource(R.string.diy_send_intent_package),
                    placeholder = "com.example.app",
                    monospace = true,
                )
                IntentField(
                    value = className,
                    onValueChange = { className = it },
                    label = stringResource(R.string.diy_send_intent_class),
                    placeholder = "com.example.app.Receiver",
                    monospace = true,
                )
                IntentField(
                    value = dataUri,
                    onValueChange = { dataUri = it },
                    label = stringResource(R.string.diy_send_intent_data_uri),
                    monospace = true,
                )
                IntentField(
                    value = label,
                    onValueChange = { label = it },
                    label = stringResource(R.string.diy_shell_command_label),
                    capitalization = KeyboardCapitalization.Sentences,
                )
            }

            TranslatableText(
                stringResId = R.string.diy_send_intent_extras_header,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )

            if (extras.isNotEmpty()) {
                RoundedCardContainer(spacing = 2.dp, cornerRadius = 20.dp) {
                    extras.forEachIndexed { index, extra ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = extra.key,
                                onValueChange = { extras[index] = extra.copy(key = it) },
                                label = { TranslatableText(R.string.diy_send_intent_extra_key) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFamily = FontFamily.Monospace)),
                                keyboardOptions =
                                    KeyboardOptions(
                                        capitalization = KeyboardCapitalization.None,
                                        autoCorrectEnabled = false,
                                    ),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = extra.value,
                                onValueChange = { extras[index] = extra.copy(value = it) },
                                label = { TranslatableText(R.string.diy_send_intent_extra_value) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFamily = FontFamily.Monospace)),
                                keyboardOptions =
                                    KeyboardOptions(
                                        capitalization = KeyboardCapitalization.None,
                                        autoCorrectEnabled = false,
                                    ),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    HapticUtil.performUIHaptic(view)
                                    extras.removeAt(index)
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_close_24),
                                    contentDescription = stringResource(R.string.action_remove),
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    HapticUtil.performUIHaptic(view)
                    extras.add(Action.IntentExtra())
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.rounded_add_24),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                TranslatableText(R.string.diy_send_intent_add_extra)
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 16.dp),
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
                            Action.SendIntent(
                                action = action.trim(),
                                target = target,
                                packageName = packageName.trim(),
                                className = className.trim(),
                                dataUri = dataUri.trim(),
                                extras =
                                    extras
                                        .map { Action.IntentExtra(it.key.trim(), it.value) }
                                        .filter { it.key.isNotEmpty() },
                                label = label.trim(),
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
private fun IntentField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String? = null,
    monospace: Boolean = false,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                .padding(12.dp),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it, fontFamily = if (monospace) FontFamily.Monospace else null) } },
            textStyle =
                if (monospace) {
                    MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFamily = FontFamily.Monospace))
                } else {
                    MaterialTheme.typography.bodyMedium
                },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            keyboardOptions =
                KeyboardOptions(
                    capitalization = capitalization,
                    autoCorrectEnabled = !monospace,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
