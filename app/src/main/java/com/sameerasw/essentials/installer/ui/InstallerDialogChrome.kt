/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerDialogChrome.kt
 * Description: Dialog chrome (positioned card, button grid, status icons, error blocks, chips)
 * ported from InstallerX Revived (ui/page/main/installer/components + dialog + widget packages).
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sameerasw.essentials.installer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sameerasw.essentials.R
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Stage params plumbing (InstallerX: dialog/DialogParams.kt + DialogInnerParams.kt)
// ---------------------------------------------------------------------------

private val emptyInnerParams = DialogInnerParams("empty")

data class DialogInnerParams(val id: String, val content: (@Composable () -> Unit)? = null)

data class DialogParams(
    val icon: DialogInnerParams = emptyInnerParams,
    val title: DialogInnerParams = emptyInnerParams,
    val subtitle: DialogInnerParams = emptyInnerParams,
    val text: DialogInnerParams = emptyInnerParams,
    val content: DialogInnerParams = emptyInnerParams,
    val buttons: DialogInnerParams = emptyInnerParams,
)

// ---------------------------------------------------------------------------
// Positioned dialog (InstallerX: components/PositionDialog.kt)
// ---------------------------------------------------------------------------

@Composable
fun PositionDialog(
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    onDismissRequest: () -> Unit,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    centerIcon: @Composable (() -> Unit)? = null,
    centerTitle: @Composable (() -> Unit)? = null,
    centerSubtitle: @Composable (() -> Unit)? = null,
    centerText: @Composable (() -> Unit)? = null,
    centerContent: @Composable (() -> Unit)? = null,
    centerButton: @Composable (() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(null) {
                        detectTapGestures {
                            onDismissRequest()
                        }
                    },
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .pointerInput(null) {
                            detectTapGestures { }
                        },
            ) {
                Surface(
                    modifier = modifier,
                    shape = shape,
                    color = containerColor,
                    tonalElevation = tonalElevation,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .sizeIn(minWidth = 280.dp, maxHeight = 650.dp)
                                .padding(DialogPadding),
                    ) {
                        // Keep the button block anchored at the bottom of the card.
                        var buttonHeightPx by remember { mutableIntStateOf(0) }
                        val buttonHeight = (buttonHeightPx / LocalDensity.current.density).dp
                        val animatedButtonHeight by animateDpAsState(
                            targetValue = buttonHeight,
                            animationSpec =
                                spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            label = "button_height",
                        )

                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .onSizeChanged { buttonHeightPx = it.height },
                        ) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                                ProvideTextStyle(value = MaterialTheme.typography.labelLarge) {
                                    Box(modifier = Modifier.padding(ButtonPadding)) {
                                        centerButton?.invoke()
                                    }
                                }
                            }
                        }

                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = animatedButtonHeight.coerceAtLeast(0.dp))
                                    .animateContentSize(
                                        animationSpec =
                                            spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessLow,
                                            ),
                                    ),
                        ) {
                            centerIcon?.let { icon ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter,
                                ) {
                                    CompositionLocalProvider(LocalContentColor provides iconContentColor) {
                                        Box(modifier = Modifier.padding(IconPadding)) {
                                            icon()
                                        }
                                    }
                                }
                            }
                            centerTitle?.let { title ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter,
                                ) {
                                    CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                                            Box(modifier = Modifier.padding(TitlePadding)) {
                                                title()
                                            }
                                        }
                                    }
                                }
                            }
                            centerSubtitle?.let { subtitle ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter,
                                ) {
                                    CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                                        Box(modifier = Modifier.padding(SubtitlePadding)) {
                                            subtitle()
                                        }
                                    }
                                }
                            }
                            val contentMode = centerContent != null
                            val body = if (contentMode) centerContent else centerText
                            body?.let { text ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.TopStart,
                                ) {
                                    CompositionLocalProvider(LocalContentColor provides textContentColor) {
                                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                            Box(
                                                modifier =
                                                    Modifier.padding(if (contentMode) ContentPadding else TextPadding),
                                            ) {
                                                text()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val DialogSinglePadding = 16.dp
private val DialogPadding = PaddingValues(top = DialogSinglePadding, bottom = DialogSinglePadding)
private val IconPadding = PaddingValues.Absolute(left = DialogSinglePadding, right = DialogSinglePadding, bottom = 12.dp)
private val TitlePadding = PaddingValues.Absolute(left = DialogSinglePadding, right = DialogSinglePadding, bottom = 12.dp)
private val SubtitlePadding = PaddingValues.Absolute(left = DialogSinglePadding, right = DialogSinglePadding, bottom = 12.dp)
private val TextPadding = PaddingValues.Absolute(left = DialogSinglePadding, right = DialogSinglePadding, bottom = 12.dp)
private val ContentPadding = PaddingValues.Absolute(bottom = 8.dp)
private val ButtonPadding = PaddingValues(start = DialogSinglePadding, end = DialogSinglePadding, bottom = 0.dp)

// ---------------------------------------------------------------------------
// Button grid (InstallerX: dialog/DialogButtons.kt + DialogButton.kt)
// ---------------------------------------------------------------------------

data class DialogButton(
    val text: String,
    val weight: Float = 1f,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun dialogButtons(
    id: String,
    content:
        @Composable () -> List<DialogButton>,
) = DialogInnerParams(id) {
    val buttons = content.invoke()
    Column(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val single = if (buttons.size > 2) buttons.size % 2 else buttons.size

        for (i in 0 until single) {
            InnerButton(buttons[i])
        }

        for (i in single until buttons.size step 2) {
            Box {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.height(IntrinsicSize.Max),
                ) {
                    buttons[i].let {
                        InnerButton(
                            it,
                            Modifier
                                .weight(it.weight)
                                .fillMaxHeight(),
                        )
                    }
                    buttons[i + 1].let {
                        InnerButton(
                            it,
                            Modifier
                                .weight(it.weight)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InnerButton(
    button: DialogButton,
    modifier: Modifier = Modifier,
) {
    TextButton(
        enabled = button.enabled,
        onClick = button.onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(4.dp),
        colors =
            androidx.compose.material3.ButtonDefaults.textButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(button.text)
    }
}

// ---------------------------------------------------------------------------
// Status icons (InstallerX: components/common.kt)
// ---------------------------------------------------------------------------

val workingIcon: @Composable () -> Unit = {
    ContainedLoadingIndicator(
        indicatorColor = MaterialTheme.colorScheme.primary,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

val failedIcon: @Composable () -> Unit = {
    Icon(
        imageVector = Icons.Rounded.ErrorOutline,
        contentDescription = null,
        modifier = Modifier.size(32.dp),
    )
}

@Composable
fun permissionIcon() {
    Icon(
        imageVector = Icons.Outlined.PrivacyTip,
        contentDescription = null,
        modifier = Modifier.size(32.dp),
    )
}

// ---------------------------------------------------------------------------
// Error / warning blocks (InstallerX: components/common.kt)
// ---------------------------------------------------------------------------

@Composable
fun ErrorTextBlock(
    summary: String,
    detail: String,
    modifier: Modifier = Modifier,
    suggestions: @Composable () -> Unit = {},
) {
    var expanded by remember(summary) { mutableStateOf(false) }
    val rotation by animateFloatAsState(targetValue = if (expanded) -180f else 0f, label = "errorRotation")

    Column(modifier = modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onErrorContainer) {
            Column(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .fillMaxWidth()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                        ) {
                            expanded = !expanded
                        }.padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        modifier =
                            Modifier
                                .padding(end = 8.dp)
                                .rotate(rotation),
                    )
                    Text(
                        text = summary,
                        fontWeight = FontWeight.Bold,
                        maxLines = Int.MAX_VALUE,
                    )
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        BasicTextField(
                            value = detail,
                            onValueChange = {},
                            readOnly = true,
                            textStyle = LocalTextStyle.current.copy(color = LocalContentColor.current),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = !expanded,
            enter = fadeIn(animationSpec = tween(delayMillis = 150)) + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            suggestions()
        }
    }
}

@Composable
fun WarningTextBlock(
    warnings: List<String>,
    modifier: Modifier = Modifier,
) {
    if (warnings.isEmpty()) return
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(12.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onErrorContainer) {
            warnings.forEachIndexed { index, text ->
                if (index > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Chips (InstallerX: widget/chip/Badge.kt + Chip.kt)
// ---------------------------------------------------------------------------

data class NoticeModel(
    val shortLabel: String,
    val fullDescription: String,
    val color: Color,
)

@Composable
fun CapsuleTag(
    modifier: Modifier = Modifier,
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
    contentColor: Color = MaterialTheme.colorScheme.primary,
) {
    Box(
        modifier =
            modifier
                .defaultMinSize(minHeight = 24.dp)
                .clip(CircleShape)
                .background(containerColor)
                .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            style =
                MaterialTheme.typography.labelMedium.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
        )
    }
}

@Composable
fun InstallInfoChipGroup(
    modifier: Modifier = Modifier,
    notices: List<NoticeModel>,
) {
    var selectedNotice by remember { mutableStateOf<NoticeModel?>(null) }

    if (notices.isEmpty()) return

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        notices.forEach { item ->
            CapsuleTag(
                text = item.shortLabel,
                contentColor = item.color,
                containerColor = item.color.copy(alpha = 0.2f),
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .clickable { selectedNotice = item },
            )
        }
    }

    selectedNotice?.let { notice ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedNotice = null },
            confirmButton = {
                TextButton(onClick = { selectedNotice = null }) {
                    Text(androidx.compose.ui.res.stringResource(R.string.installer_ok))
                }
            },
            title = {
                Text(
                    text = notice.shortLabel,
                    color = notice.color,
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                SelectionContainer(
                    modifier =
                        Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = notice.fullDescription,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Chip(
    modifier: Modifier = Modifier,
    selected: Boolean,
    useHaptic: Boolean = true,
    onClick: () -> Unit,
    label: String,
    icon: ImageVector? = null,
    iconRes: Int? = null,
) {
    val haptic = LocalHapticFeedback.current
    FilterChip(
        modifier = modifier,
        selected = selected,
        onClick = {
            if (useHaptic) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        label = { Text(label) },
        leadingIcon = {
            when {
                icon != null ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                iconRes != null ->
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                else -> {}
            }
        },
        colors =
            FilterChipDefaults.filterChipColors(
                iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
            ),
    )
}

/** Stagger helper used by suggestion chip entrance animations. */
suspend fun staggered(index: Int) {
    delay(50L + index * 50L)
}
