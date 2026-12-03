/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Package Installer
 * File: InstallerInfoWidgets.kt
 * Description: Install dialog info widgets (icon header, marquee title with extra button,
 * version/SDK/size subtitle block, selection cards, permission cards, notice chips) ported
 * from InstallerX Revived (InstallInfoDialog / InstallChoiceDialog / chip group).
 */

package com.sameerasw.essentials.installer.ui

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.R
import com.sameerasw.essentials.installer.PackageAnalysis
import com.sameerasw.essentials.installer.PermissionEntry
import android.graphics.drawable.Drawable
import kotlinx.coroutines.launch

/** Formats a byte count the same way InstallerX's ui.util.formatSize does. */
@Composable
fun formatInstallerSize(bytes: Long): String {
    val context = LocalContext.current
    return android.text.format.Formatter.formatShortFileSize(context, bytes)
}

/** Maps an SDK int to its Android version nickname when known. */
fun Int.toAndroidVersionName(): String = when (this) {
    21 -> "Lollipop"
    22 -> "Lollipop"
    23 -> "Marshmallow"
    24 -> "Nougat"
    25 -> "Nougat"
    26 -> "Oreo"
    27 -> "Oreo"
    28 -> "Pie"
    29 -> "Q"
    30 -> "R"
    31 -> "S"
    32 -> "S"
    33 -> "Tiramisu"
    34 -> "Upside-down Cake"
    35 -> "Vanilla Ice Cream"
    36 -> "Baklava"
    37 -> "Cinnamon Bun"
    else -> ""
}

/** Copies [text] to the clipboard and toasts the InstallerX style confirmation. */
@Composable
fun rememberCopyToClipboard(): (String) -> Unit {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return { text ->
        scope.launch {
            runCatching { clipboard.setClipEntry(ClipData.newPlainText("Essentials", text).toClipEntry()) }
            android.widget.Toast
                .makeText(context, context.getString(R.string.installer_copied_format, text), android.widget.Toast.LENGTH_SHORT)
                .show()
        }
    }
}

// ---------------------------------------------------------------------------
// Header pieces (InstallerX: InstallInfoDialog icon + title)
// ---------------------------------------------------------------------------

@Composable
fun AppIconHeader(icon: Drawable?) {
    AnimatedContent(
        targetState = icon,
        transitionSpec = {
            fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(150))
        },
        label = "IconLoadAnimation",
    ) { iconDrawable ->
        Box(
            modifier =
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = iconDrawable?.toBitmapOrNull()?.asImageBitmap()
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun Drawable.toBitmapOrNull(): android.graphics.Bitmap? =
    runCatching {
        if (this is android.graphics.drawable.BitmapDrawable) {
            bitmap
        } else {
            val w = if (intrinsicWidth > 0) intrinsicWidth else 128
            val h = if (intrinsicHeight > 0) intrinsicHeight else 128
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            setBounds(0, 0, w, h)
            draw(canvas)
            bmp
        }
    }.getOrNull()

@Composable
fun AppTitleLine(
    label: String,
    showExtra: Boolean,
    extraIconRes: Int?,
    onExtraClick: () -> Unit,
) {
    val copy = rememberCopyToClipboard()
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.animateContentSize(),
    ) {
        Text(
            text = label,
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .basicMarquee()
                    .pointerInput(label) {
                        detectTapGestures(onLongPress = { copy(label) })
                    },
        )
        AnimatedVisibility(
            visible = showExtra,
            enter = fadeIn() + slideInHorizontally { it },
            exit = fadeOut() + slideOutHorizontally { it },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .size(24.dp),
                    colors =
                        IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    onClick = onExtraClick,
                ) {
                    if (extraIconRes != null) {
                        Icon(
                            painter = painterResource(extraIconRes),
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Subtitle block (InstallerX: InstallInfoDialog subtitle: package + version + sdk + size)
// ---------------------------------------------------------------------------

@Composable
@Suppress("CyclomaticComplexMethod")
fun InstallSubtitle(
    analysis: PackageAnalysis,
    displaySdk: Boolean,
    displaySize: Boolean,
) {
    val copy = rememberCopyToClipboard()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Package name row (long press copies).
        Text(
            stringResource(R.string.installer_package_name, analysis.packageName),
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .basicMarquee()
                    .pointerInput(analysis.packageName) {
                        detectTapGestures(onLongPress = { copy(analysis.packageName) })
                    },
        )

        // Version block.
        Spacer(modifier = Modifier.size(8.dp))
        if (!analysis.isUpdate) {
            Text(
                text =
                    stringResource(
                        R.string.installer_version,
                        analysis.versionName ?: "?",
                        analysis.versionCode.toString(),
                    ),
                textAlign = TextAlign.Center,
                modifier = Modifier.basicMarquee(),
            )
        } else {
            var singleLine by remember { mutableStateOf(true) }
            var animate by remember { mutableStateOf(false) }
            Box(
                modifier =
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        singleLine = !singleLine
                        animate = true
                    },
            ) {
                AnimatedContent(
                    targetState = singleLine,
                    transitionSpec = {
                        if (animate) {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(200)) using
                                SizeTransform { _, _ -> tween(250) }
                        } else {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        }
                    },
                    label = "VersionViewAnimation",
                ) { single ->
                    if (single) {
                        VersionCompareSingleLine(analysis)
                    } else {
                        VersionCompareMultiLine(analysis)
                    }
                }
            }
        }

        // SDK block.
        if (displaySdk) {
            AnimatedVisibility(visible = true) {
                var sdkExpanded by remember { mutableStateOf(false) }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { sdkExpanded = !sdkExpanded },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SdkInfoCompact(
                            label = stringResource(R.string.installer_min_short, analysis.minSdk.toString()),
                            newSdk = analysis.minSdk,
                            oldSdk = analysis.installedMinSdk.takeIf { analysis.isUpdate && it > 0 },
                            expanded = sdkExpanded,
                            checkCompat = true,
                        )
                        SdkInfoCompact(
                            label = stringResource(R.string.installer_target_short, analysis.targetSdk.toString()),
                            newSdk = analysis.targetSdk,
                            oldSdk = analysis.installedTargetSdk.takeIf { analysis.isUpdate && it > 0 },
                            expanded = sdkExpanded,
                            checkCompat = false,
                        )
                    }
                }
            }
        }

        // Size block.
        val totalSize = analysis.apkSet.totalSize
        if (displaySize && totalSize > 0L) {
            AnimatedVisibility(visible = true) {
                Column {
                    Spacer(modifier = Modifier.size(8.dp))
                    SizeInfoDisplay(
                        oldSize = analysis.installedSize,
                        newSize = totalSize,
                    )
                }
            }
        }
    }
}

@Composable
private fun VersionCompareMultiLine(analysis: PackageAnalysis) {
    val isDowngrade = analysis.isDowngrade
    val isOverwrite = analysis.versionCode == analysis.installedVersionCode
    val statusColor = if (isDowngrade) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    val oldVersionFormatted =
        stringResource(
            R.string.installer_version_short,
            analysis.installedVersionName ?: "?",
            analysis.installedVersionCode?.toString() ?: "?",
        )
    val newVersionFormatted =
        stringResource(R.string.installer_version_short, analysis.versionName ?: "?", analysis.versionCode.toString())

    val oldPrefix = stringResource(R.string.installer_prefix_current)
    val newPrefix =
        stringResource(
            when {
                isDowngrade -> R.string.installer_prefix_downgrade
                isOverwrite -> R.string.installer_prefix_overwrite
                else -> R.string.installer_prefix_upgrade
            },
        )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.installer_version_with_prefix, oldPrefix, oldVersionFormatted),
            textAlign = TextAlign.Center,
            modifier = Modifier.basicMarquee(),
        )
        Icon(
            imageVector = Icons.Outlined.ArrowDropDown,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = stringResource(R.string.installer_version_with_prefix, newPrefix, newVersionFormatted),
            color = statusColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.basicMarquee(),
        )
    }
}

@Composable
private fun VersionCompareSingleLine(analysis: PackageAnalysis) {
    val isDowngrade = analysis.isDowngrade
    val color = if (isDowngrade) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val oldVersionText =
        stringResource(
            R.string.installer_version_short,
            analysis.installedVersionName ?: "?",
            analysis.installedVersionCode?.toString() ?: "?",
        )
    val newVersionText =
        stringResource(R.string.installer_version2, analysis.versionName ?: "?", analysis.versionCode.toString())

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
    ) {
        Text(text = oldVersionText, textAlign = TextAlign.Center)
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(24.dp),
        )
        Text(text = newVersionText, color = color, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SdkInfoCompact(
    label: String,
    newSdk: Int,
    oldSdk: Int?,
    expanded: Boolean,
    checkCompat: Boolean,
) {
    val showComparison = oldSdk != null
    val isIncompatible = checkCompat && newSdk > android.os.Build.VERSION.SDK_INT

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)) {
        if (showComparison) {
            val isDown = newSdk < (oldSdk ?: 0)
            val color = if (isDown || isIncompatible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(24.dp),
            )
            if (expanded) {
                SdkValueWithIcon(sdk = newSdk, color = color)
            } else {
                Text(text = newSdk.toString(), color = color, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val textColor = if (isIncompatible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            if (expanded) {
                Text(text = label.substringBefore(':') + ": ", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.size(4.dp))
                SdkValueWithIcon(sdk = newSdk, color = textColor)
            } else {
                Text(text = label, color = textColor, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SdkValueWithIcon(
    sdk: Int,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = sdk.toString(), color = color, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.size(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.1f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_android_24),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.size(2.dp))
            Text(
                text = sdk.toAndroidVersionName(),
                color = color,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SizeInfoDisplay(
    oldSize: Long,
    newSize: Long,
) {
    val showComparison = oldSize > 0L
    var showDiffOnly by remember { mutableStateOf(false) }

    Box(
        modifier =
            Modifier.clickable(
                enabled = showComparison,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { showDiffOnly = !showDiffOnly },
    ) {
        AnimatedContent(
            targetState = showComparison && showDiffOnly,
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(200)) using
                    SizeTransform { _, _ -> tween(250) }
            },
            label = "SizeDisplayAnimation",
        ) { isDiffMode ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
            ) {
                Text(
                    text = stringResource(R.string.installer_package_size_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (isDiffMode) {
                    val diff = newSize - oldSize
                    val diffString =
                        when {
                            diff > 0 -> "+" + formatInstallerSize(kotlin.math.abs(diff))
                            diff < 0 -> "-" + formatInstallerSize(kotlin.math.abs(diff))
                            else -> formatInstallerSize(diff)
                        }
                    Text(
                        text = diffString,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                } else {
                    if (showComparison) {
                        Text(
                            text = formatInstallerSize(oldSize),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(24.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.size(4.dp))
                    }
                    Text(
                        text = formatInstallerSize(newSize),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Selection cards (InstallerX: InstallChoiceDialog cards)
// ---------------------------------------------------------------------------

@Composable
fun AnalysisSelectionCard(
    analysis: PackageAnalysis,
    selected: Boolean,
    multiVersion: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val containerColor =
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val contentColor = androidx.compose.material3.contentColorFor(containerColor)

    Card(
        modifier = modifier,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
            onClick()
        },
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (multiVersion) {
                RadioButton(selected = selected, onClick = null)
            } else {
                Checkbox(checked = selected, onCheckedChange = null)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp),
            ) {
                Text(
                    analysis.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    analysis.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.basicMarquee(),
                    color = contentColor.copy(alpha = 0.7f),
                )
                Text(
                    text =
                        stringResource(
                            R.string.installer_version,
                            analysis.versionName ?: "?",
                            analysis.versionCode.toString(),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.7f),
                )
                Text(
                    text = stringResource(R.string.installer_file_name, analysis.fileName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
fun PermissionCard(permission: PermissionEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier =
                Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = permission.label,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = permission.name,
                style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current.copy(alpha = 0.7f),
            )
            if (permission.description != null) {
                Text(
                    text = permission.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(alpha = 0.7f),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Notice chips (InstallerX: InstallStateUiMapper domain→UI notices)
// ---------------------------------------------------------------------------

@Composable
fun buildInstallNotices(analysis: PackageAnalysis): List<NoticeModel> {
    val error = MaterialTheme.colorScheme.error
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val notices = mutableListOf<NoticeModel>()

    if (analysis.isDowngrade) {
        notices += NoticeModel(
            shortLabel = stringResource(R.string.tag_downgrade),
            fullDescription = stringResource(R.string.installer_notice_downgrade),
            color = error,
        )
    }
    when {
        !analysis.isUpdate ->
            notices += NoticeModel(
                shortLabel = stringResource(R.string.tag_new_install),
                fullDescription = stringResource(R.string.installer_notice_new_install),
                color = primary,
            )

        analysis.signatureMismatch ->
            notices += NoticeModel(
                shortLabel = stringResource(R.string.tag_signature),
                fullDescription = stringResource(R.string.installer_notice_signature_mismatch),
                color = error,
            )

        analysis.signatureUnknown ->
            notices += NoticeModel(
                shortLabel = stringResource(R.string.tag_signature),
                fullDescription = stringResource(R.string.installer_notice_signature_unknown),
                color = error,
            )

        analysis.signatureMatch ->
            notices += NoticeModel(
                shortLabel = stringResource(R.string.tag_signature_match),
                fullDescription = stringResource(R.string.installer_notice_signature_match),
                color = primary,
            )
    }
    if (analysis.isIncompatibleSdk) {
        notices += NoticeModel(
            shortLabel = stringResource(R.string.tag_sdk),
            fullDescription = stringResource(R.string.installer_notice_sdk_incompatible),
            color = error,
        )
    }
    if (analysis.isIdentical) {
        notices += NoticeModel(
            shortLabel = stringResource(R.string.tag_identical),
            fullDescription = stringResource(R.string.installer_notice_identical),
            color = tertiary,
        )
    }
    return notices
}
