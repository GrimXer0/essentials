/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Interaction Features
 * File: PieSubSettingsUI.kt
 * Description: Fullscreen sub-pages for Pie Control (ported from Piene's Look / Handle / sliders / behaviour).
 *              Nested under the "Pie Control" feature, in the same style as the Island sub-pages.
 */

package com.sameerasw.essentials.ui.features.interaction

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.FeatureSettingsActivity
import com.sameerasw.essentials.R
import com.sameerasw.essentials.pie.HandleColorMode
import com.sameerasw.essentials.pie.HandleShape
import com.sameerasw.essentials.domain.model.AppSelection
import com.sameerasw.essentials.pie.HapticStrength
import com.sameerasw.essentials.pie.PieCenterMode
import com.sameerasw.essentials.pie.PieColorStyle
import com.sameerasw.essentials.pie.PieConfigStore
import com.sameerasw.essentials.pie.PieMotionStyle
import com.sameerasw.essentials.pie.PieSoundMode
import com.sameerasw.essentials.pie.PieThemeId
import com.sameerasw.essentials.pie.PieneConfig
import com.sameerasw.essentials.pie.SliderKind
import com.sameerasw.essentials.services.PieControlAccessibilityService
import com.sameerasw.essentials.ui.components.sliders.ConfigSliderItem
import com.sameerasw.essentials.ui.core.cards.FeatureCard
import com.sameerasw.essentials.ui.core.cards.IconToggleItem
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.ui.features.display.sheets.IslandModeDropdownItem
import com.sameerasw.essentials.ui.core.pickers.SegmentedPicker
import com.sameerasw.essentials.ui.core.sheets.AppSelectionSheet
import com.sameerasw.essentials.utils.HapticUtil
import kotlin.math.roundToInt

const val PIE_THEME_FEATURE_ID = "Theme"
const val PIE_MOTION_FEATURE_ID = "Animation"
const val PIE_HANDLE_FEATURE_ID = "Handle"
const val PIE_SLIDERS_FEATURE_ID = "Sliders"
const val PIE_BEHAVIOR_FEATURE_ID = "Behavior"

internal val PIE_SUB_PAGES =
    listOf(
        Triple(PIE_THEME_FEATURE_ID, R.string.feat_pie_theme_title, R.drawable.rounded_palette_24),
        Triple(PIE_MOTION_FEATURE_ID, R.string.feat_pie_motion_title, R.drawable.rounded_refresh_24),
        Triple(PIE_HANDLE_FEATURE_ID, R.string.feat_pie_handle_title, R.drawable.rounded_touch_app_24),
        Triple(PIE_SLIDERS_FEATURE_ID, R.string.feat_pie_sliders_title, R.drawable.rounded_volume_up_24),
        Triple(PIE_BEHAVIOR_FEATURE_ID, R.string.feat_pie_behavior_title, R.drawable.rounded_settings_24),
    )

@Composable
private fun pieConfigScope(
    content: @Composable (PieneConfig, (PieneConfig) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(PieConfigStore.load(context)) }
    val save: (PieneConfig) -> Unit = { updated ->
        val next = updated.sanitized()
        config = next
        PieConfigStore.save(context, next)
        PieControlAccessibilityService.syncNow()
    }
    content(config, save)
}

@Composable
private fun PieSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 8.dp),
    )
}

// ---------------------------------------------------------------------------
//  Parent page: the card grid that navigates into each fullscreen sub-page
// ---------------------------------------------------------------------------

@Composable
fun PieSubPageCards(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    RoundedCardContainer(
        modifier = modifier.fillMaxWidth(),
        spacing = 2.dp,
        cornerRadius = 24.dp,
    ) {
        PIE_SUB_PAGES.forEach { (featureId, titleRes, iconRes) ->
            FeatureCard(
                whatsNewId = featureId,
                title = titleRes,
                iconRes = iconRes,
                isEnabled = true,
                showToggle = false,
                onToggle = {},
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    context.startActivity(
                        Intent(context, FeatureSettingsActivity::class.java).apply {
                            putExtra("feature", featureId)
                        }
                    )
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------
//  1. Pie theme: 2 theme cards + per-theme customization + "in every theme"
// ---------------------------------------------------------------------------

@Composable
fun PieThemeSettingsUI(modifier: Modifier = Modifier) {
    pieConfigScope { config, save ->
        val look = config.look
        val cust = look.currentCustomization()

        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Theme picker
            RoundedCardContainer(spacing = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                        .padding(top = 12.dp),
                ) {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    SegmentedPicker(
                        items = PieThemeId.entries.toList(),
                        selectedItem = look.activeTheme,
                        onItemSelected = { save(config.copy(look = look.copy(activeTheme = it))) },
                        labelProvider = { it.label },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            PieSectionLabel("Customize ${look.activeTheme.label}")
            ThemeCustomizationCard(cust) { updated -> save(config.copy(look = look.withCurrentCustomization(updated))) }

            PieSectionLabel("In every theme")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundedCardContainer(spacing = 2.dp) {
                    ConfigSliderItem(
                        title = "Pie size",
                        value = look.pieSizeDp.toFloat(),
                        onValueChange = { save(config.copy(look = look.copy(pieSizeDp = it.roundToInt()))) },
                        valueRange = 150f..300f,
                        increment = 2f,
                        iconRes = R.drawable.rounded_magnify_fullscreen_24,
                        valueFormatter = { "${it.roundToInt()} dp" },
                    )
                }
                RoundedCardContainer(spacing = 2.dp) {
                    IconToggleItem(
                        iconRes = R.drawable.rounded_arrows_outward_24,
                        title = "Fill the edge",
                        description = "Slices spread along the whole edge, however many. The outer ring follows them.",
                        isChecked = look.fillTheEdge,
                        onCheckedChange = { save(config.copy(look = look.copy(fillTheEdge = it))) },
                    )
                }
                RoundedCardContainer(spacing = 2.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                            .padding(top = 12.dp),
                    ) {
                        Text(
                            text = "Center of the pie",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SegmentedPicker(
                            items = PieCenterMode.entries.toList(),
                            selectedItem = look.centerMode,
                            onItemSelected = { save(config.copy(look = look.copy(centerMode = it))) },
                            labelProvider = { it.label },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                RoundedCardContainer(spacing = 2.dp) {
                    IslandModeDropdownItem(
                        iconRes = R.drawable.rounded_music_note_24,
                        title = "Sound",
                        selected = look.soundMode.name,
                        options = PieSoundMode.entries.map { it.name to it.label },
                        onSelected = { value ->
                            PieSoundMode.entries.firstOrNull { it.name == value }?.let {
                                save(config.copy(look = look.copy(soundMode = it)))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeCustomizationCard(
    cust: com.sameerasw.essentials.pie.ThemeCustomization,
    onCommit: (com.sameerasw.essentials.pie.ThemeCustomization) -> Unit,
) {
    val colorLabels = PieColorStyle.entries.associate { it to shortColorStyleLabel(it) }
    val resetDefaults = remember(cust) { defaultThemeCustomization(cust) }
    RoundedCardContainer(spacing = 2.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceBright)
                .padding(top = 12.dp),
        ) {
            Text(
                text = "Color",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SegmentedPicker(
                items = PieColorStyle.entries.toList(),
                selectedItem = cust.colorStyle,
                onItemSelected = { onCommit(cust.copy(colorStyle = it)) },
                labelProvider = { colorLabels[it].orEmpty() },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        ConfigSliderItem(
            title = "Center hole",
            value = cust.holePercent.toFloat(),
            onValueChange = { onCommit(cust.copy(holePercent = it.roundToInt())) },
            valueRange = 28f..56f,
            increment = 1f,
            iconRes = R.drawable.rounded_circle_24,
            valueFormatter = { "${it.roundToInt()}%" },
        )
        ConfigSliderItem(
            title = "Slice gap",
            value = cust.sliceGapDp.toFloat(),
            onValueChange = { onCommit(cust.copy(sliceGapDp = it.roundToInt())) },
            valueRange = 0f..12f,
            increment = 1f,
            iconRes = R.drawable.rounded_remove_24,
            valueFormatter = { "${it.roundToInt()} dp" },
        )
        ConfigSliderItem(
            title = "Corner roundness",
            value = cust.cornerRadiusDp.toFloat(),
            onValueChange = { onCommit(cust.copy(cornerRadiusDp = it.roundToInt())) },
            valueRange = 4f..26f,
            increment = 1f,
            iconRes = R.drawable.rounded_rounded_corner_24,
            valueFormatter = { "${it.roundToInt()} dp" },
        )
        ConfigSliderItem(
            title = "Slider band thickness",
            value = cust.sliderBandThicknessDp.toFloat(),
            onValueChange = { onCommit(cust.copy(sliderBandThicknessDp = it.roundToInt())) },
            valueRange = 24f..56f,
            increment = 1f,
            iconRes = R.drawable.rounded_line_weight_24,
            valueFormatter = { "${it.roundToInt()} dp" },
        )
        ConfigSliderItem(
            title = "Shadow strength",
            value = cust.shadowPercent.toFloat(),
            onValueChange = { onCommit(cust.copy(shadowPercent = it.roundToInt())) },
            valueRange = 0f..100f,
            increment = 1f,
            iconRes = R.drawable.rounded_blur_on_24,
            valueFormatter = { "${it.roundToInt()}%" },
        )
        ConfigSliderItem(
            title = "Shadow softness",
            value = cust.shadowSoftnessPercent.toFloat(),
            onValueChange = { onCommit(cust.copy(shadowSoftnessPercent = it.roundToInt())) },
            valueRange = 0f..100f,
            increment = 1f,
            iconRes = R.drawable.rounded_blur_on_24,
            valueFormatter = { "${it.roundToInt()}%" },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_blur_on_24,
            title = "Bevel",
            description = "Light along each slice's top edge",
            isChecked = cust.bevelEnabled,
            onCheckedChange = { onCommit(cust.copy(bevelEnabled = it)) },
        )
        ConfigSliderItem(
            title = "Dim behind the pie",
            value = cust.dimPercent.toFloat(),
            onValueChange = { onCommit(cust.copy(dimPercent = it.roundToInt())) },
            valueRange = 0f..80f,
            increment = 1f,
            iconRes = R.drawable.rounded_blur_on_24,
            valueFormatter = { "${it.roundToInt()}%" },
        )
        ConfigSliderItem(
            title = "Icon size",
            value = cust.iconSizeDp.toFloat(),
            onValueChange = { onCommit(cust.copy(iconSizeDp = it.roundToInt())) },
            valueRange = 16f..34f,
            increment = 1f,
            iconRes = R.drawable.rounded_apps_24,
            valueFormatter = { "${it.roundToInt()} dp" },
        )

        Text(
            text = "Reset this theme",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCommit(resetDefaults) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun shortColorStyleLabel(style: PieColorStyle): String =
    when (style) {
        PieColorStyle.TONAL -> "Tonal"
        PieColorStyle.VIBRANT -> "Vibrant"
        PieColorStyle.MONOCHROME -> "Mono"
    }

private fun defaultThemeCustomization(current: com.sameerasw.essentials.pie.ThemeCustomization): com.sameerasw.essentials.pie.ThemeCustomization =
    com.sameerasw.essentials.pie.ThemeCustomization(colorStyle = current.colorStyle)

// ---------------------------------------------------------------------------
//  2. Pie motion: speed slider + 8 style options
// ---------------------------------------------------------------------------

@Composable
fun PieMotionSettingsUI(modifier: Modifier = Modifier) {
    pieConfigScope { config, save ->
        val look = config.look
        val cust = look.currentCustomization()
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundedCardContainer(spacing = 2.dp) {
                ConfigSliderItem(
                    title = "Speed",
                    description = "How fast the pie animates for the current theme.",
                    value = cust.motionSpeedPercent.toFloat(),
                    onValueChange = {
                        save(
                            config.copy(
                                look = look.withCurrentCustomization(cust.copy(motionSpeedPercent = it.roundToInt()))
                            )
                        )
                    },
                    valueRange = 50f..180f,
                    increment = 5f,
                    iconRes = R.drawable.rounded_timer_24,
                    valueFormatter = { "${it.roundToInt()}%" },
                )
            }

            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                        .padding(top = 12.dp, bottom = 10.dp),
                ) {
                    Text(
                        text = "Style",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PieMotionStyle.entries.chunked(2).forEach { rowStyles ->
                        SegmentedPicker(
                            items = rowStyles,
                            selectedItem = cust.motionStyle,
                            onItemSelected = { style ->
                                save(
                                    config.copy(
                                        look = look.withCurrentCustomization(cust.copy(motionStyle = style)),
                                    ),
                                )
                            },
                            labelProvider = { it.label },
                            iconProvider = { style ->
                                Icon(
                                    painter = painterResource(motionStyleIcon(style)),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 1.dp),
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun motionStyleIcon(style: PieMotionStyle): Int =
    when (style) {
        PieMotionStyle.FAN -> R.drawable.rounded_toys_fan_24
        PieMotionStyle.RIPPLE -> R.drawable.rounded_blur_on_24
        PieMotionStyle.CASCADE -> R.drawable.rounded_grain_24
        PieMotionStyle.FLIP -> R.drawable.rounded_splitscreen_24
        PieMotionStyle.GATHER -> R.drawable.rounded_hub_24
        PieMotionStyle.SWEEP -> R.drawable.rounded_explore_24
        PieMotionStyle.SCALE -> R.drawable.rounded_magnify_fullscreen_24
        PieMotionStyle.FADE -> R.drawable.rounded_opacity_24
    }

// ---------------------------------------------------------------------------
//  3. Pie handle: left / right, size, shape, color, visibility, keyboard
// ---------------------------------------------------------------------------

@Composable
fun PieHandleSettingsUI(modifier: Modifier = Modifier) {
    pieConfigScope { config, save ->
        val h = config.handle
        var editingRightSide by remember { mutableStateOf(false) }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PieSectionLabel("Where to swipe from")
            RoundedCardContainer(spacing = 2.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_touch_app_24,
                    title = "Left edge",
                    description = "Swipe in from the left side",
                    isChecked = h.leftEdgeEnabled,
                    onCheckedChange = { save(config.copy(handle = h.copy(leftEdgeEnabled = it))) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_touch_app_24,
                    title = "Right edge",
                    description = "Swipe in from the right side",
                    isChecked = h.rightEdgeEnabled,
                    onCheckedChange = { save(config.copy(handle = h.copy(rightEdgeEnabled = it))) },
                )
            }

            PieSectionLabel("Size and position")
            if (!h.sameOnBothSides) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .padding(bottom = 2.dp),
                ) {
                    SegmentedPicker(
                        items = listOf(false, true),
                        selectedItem = editingRightSide,
                        onItemSelected = { editingRightSide = it },
                        labelProvider = { if (it) "Right side" else "Left side" },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val activeLen = if (!h.sameOnBothSides && editingRightSide) h.rightLengthDp else h.lengthDp
            val activeThick = if (!h.sameOnBothSides && editingRightSide) h.rightThicknessDp else h.thicknessDp
            val activeHeight = if (!h.sameOnBothSides && editingRightSide) h.rightHeightPercent else h.heightPercent

            RoundedCardContainer(spacing = 2.dp) {
                ConfigSliderItem(
                    title = "Length",
                    value = activeLen.toFloat(),
                    onValueChange = {
                        val iv = it.roundToInt()
                        save(
                            config.copy(
                                handle =
                                    when {
                                        h.sameOnBothSides -> h.copy(lengthDp = iv, rightLengthDp = iv)
                                        editingRightSide -> h.copy(rightLengthDp = iv)
                                        else -> h.copy(lengthDp = iv)
                                    }
                            )
                        )
                    },
                    valueRange = 40f..220f,
                    increment = 2f,
                    iconRes = R.drawable.rounded_arrows_outward_24,
                    valueFormatter = { "${it.roundToInt()} dp" },
                )
                ConfigSliderItem(
                    title = "Thickness",
                    value = activeThick.toFloat(),
                    onValueChange = {
                        val iv = it.roundToInt()
                        save(
                            config.copy(
                                handle =
                                    when {
                                        h.sameOnBothSides -> h.copy(thicknessDp = iv, rightThicknessDp = iv)
                                        editingRightSide -> h.copy(rightThicknessDp = iv)
                                        else -> h.copy(thicknessDp = iv)
                                    }
                            )
                        )
                    },
                    valueRange = 3f..18f,
                    increment = 1f,
                    iconRes = R.drawable.rounded_line_weight_24,
                    valueFormatter = { "${it.roundToInt()} dp" },
                )
                ConfigSliderItem(
                    title = "Height on screen",
                    value = activeHeight.toFloat(),
                    onValueChange = {
                        val iv = it.roundToInt()
                        save(
                            config.copy(
                                handle =
                                    when {
                                        h.sameOnBothSides -> h.copy(heightPercent = iv, rightHeightPercent = iv)
                                        editingRightSide -> h.copy(rightHeightPercent = iv)
                                        else -> h.copy(heightPercent = iv)
                                    }
                            )
                        )
                    },
                    valueRange = 12f..88f,
                    increment = 1f,
                    iconRes = R.drawable.rounded_center_focus_strong_24,
                    valueFormatter = { "${it.roundToInt()}%" },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_arrows_outward_24,
                    title = "Same on both sides",
                    description = "Left and right always match",
                    isChecked = h.sameOnBothSides,
                    onCheckedChange = { checked ->
                        save(
                            config.copy(
                                handle =
                                    if (checked)
                                        h.copy(
                                            sameOnBothSides = true,
                                            rightLengthDp = h.lengthDp,
                                            rightThicknessDp = h.thicknessDp,
                                            rightHeightPercent = h.heightPercent,
                                        )
                                    else h.copy(sameOnBothSides = false)
                            )
                        )
                    },
                )
            }

            PieSectionLabel("Look")
            RoundedCardContainer(spacing = 6.dp) {
                IslandModeDropdownItem(
                    iconRes = R.drawable.rounded_rounded_corner_24,
                    title = "Shape",
                    selected = h.shape.name,
                    options = HandleShape.entries.map { it.name to it.label },
                    onSelected = { value ->
                        HandleShape.entries.firstOrNull { it.name == value }?.let {
                            save(config.copy(handle = h.copy(shape = it)))
                        }
                    },
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                        .padding(top = 12.dp),
                ) {
                    Text(
                        text = "Color",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    SegmentedPicker(
                        items = HandleColorMode.entries.toList(),
                        selectedItem = h.colorMode,
                        onItemSelected = { save(config.copy(handle = h.copy(colorMode = it))) },
                        labelProvider = { it.label },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (h.colorMode == HandleColorMode.CUSTOM) {
                        val customSwatches =
                            listOf(
                                0xFFF4B8A0L,
                                0xFFFFFFFFL,
                                0xFF90CAF9L,
                                0xFFA5D6A7L,
                                0xFFFFCC80L,
                                0xFFCE93D8L,
                            )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            customSwatches.forEach { argb ->
                                val chosen = h.customColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (chosen) 2.5.dp else 1.dp,
                                            color = if (chosen) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape,
                                        )
                                        .clickable { save(config.copy(handle = h.copy(customColorArgb = argb))) }
                                )
                            }
                        }
                    }
                }

                ConfigSliderItem(
                    title = "Visibility",
                    value = h.visibilityPercent.toFloat(),
                    onValueChange = { save(config.copy(handle = h.copy(visibilityPercent = it.roundToInt()))) },
                    valueRange = 0f..100f,
                    increment = 1f,
                    iconRes = R.drawable.rounded_blur_on_24,
                    valueFormatter = { "${it.roundToInt()}%" },
                )
            }

            PieSectionLabel("Keyboard")
            RoundedCardContainer(spacing = 2.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_keyboard_24,
                    title = "Stay above the keyboard",
                    description = "Moves up while you type",
                    isChecked = h.stayAboveKeyboard,
                    onCheckedChange = { save(config.copy(handle = h.copy(stayAboveKeyboard = it))) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  4. Pie sliders: top / middle / bottom picker + "tap to set"
// ---------------------------------------------------------------------------

@Composable
fun PieSlidersSettingsUI(modifier: Modifier = Modifier) {
    pieConfigScope { config, save ->
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SliderRow("Top slider", config.topSlider) { save(config.copy(topSlider = it)) }
            SliderRow("Middle slider", config.middleSlider) { save(config.copy(middleSlider = it)) }
            SliderRow("Bottom slider", config.bottomSlider) { save(config.copy(bottomSlider = it)) }
            RoundedCardContainer(spacing = 2.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_touch_app_24,
                    title = "Tap a slider to set",
                    description = "Release sets the value, drag moves the thumb",
                    isChecked = config.sliderTapToSet,
                    onCheckedChange = { save(config.copy(sliderTapToSet = it)) },
                )
            }
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: SliderKind,
    onValueChange: (SliderKind) -> Unit,
) {
    RoundedCardContainer(spacing = 2.dp) {
        IslandModeDropdownItem(
            iconRes = sliderKindIcon(value),
            title = title,
            selected = value.name,
            options = SliderKind.entries.map { it.name to it.label },
            onSelected = { picked ->
                SliderKind.entries.firstOrNull { it.name == picked }?.let(onValueChange)
            },
        )
    }
}

private fun sliderKindIcon(kind: SliderKind): Int =
    when (kind) {
        SliderKind.OFF -> R.drawable.rounded_close_24
        SliderKind.BRIGHTNESS -> R.drawable.rounded_lightbulb_24
        SliderKind.MEDIA_VOLUME -> R.drawable.rounded_volume_up_24
        SliderKind.RING_VOLUME -> R.drawable.rounded_ring_volume_24
        SliderKind.ALARM_VOLUME -> R.drawable.rounded_alarm_on_24
        SliderKind.FLASHLIGHT -> R.drawable.rounded_flashlight_on_24
        SliderKind.MEDIA_SEEK -> R.drawable.rounded_av_timer_24
    }

// ---------------------------------------------------------------------------
//  5. Pie behavior: haptics, interaction, auto-pause
// ---------------------------------------------------------------------------

@Composable
fun PieBehaviorSettingsUI(modifier: Modifier = Modifier) {
    val view = LocalView.current
    pieConfigScope { config, save ->
        val s = config.settings
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PieSectionLabel("Haptics")
            RoundedCardContainer(spacing = 2.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_touch_app_24,
                    title = "Haptic feedback",
                    description = "Vibrate when the pie opens, crosses and picks",
                    isChecked = s.hapticFeedback,
                    onCheckedChange = { save(config.copy(settings = s.copy(hapticFeedback = it))) },
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.shapes.extraSmall)
                        .padding(top = 12.dp)
                        .alpha(if (s.hapticFeedback) 1f else 0.4f),
                ) {
                    Text(
                        text = "Strength",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    SegmentedPicker(
                        items = HapticStrength.entries.toList(),
                        selectedItem = s.hapticStrength,
                        onItemSelected = { save(config.copy(settings = s.copy(hapticStrength = it))) },
                        labelProvider = { it.label },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            PieSectionLabel("Interaction")
            RoundedCardContainer(spacing = 2.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_touch_app_24,
                    title = "Flick to select",
                    description = "A quick flick onto a slice selects it without lifting",
                    isChecked = s.flickToSelect,
                    onCheckedChange = { save(config.copy(settings = s.copy(flickToSelect = it))) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_center_focus_strong_24,
                    title = "Center tooltip",
                    description = "Show what's under your finger in the hole",
                    isChecked = s.centerTooltip,
                    onCheckedChange = { save(config.copy(settings = s.copy(centerTooltip = it))) },
                )
                ConfigSliderItem(
                    title = "Hold delay",
                    description = "Pause on a slice for this long to trigger its hold action",
                    value = (s.holdDelayMs / 1000f),
                    onValueChange = { save(config.copy(settings = s.copy(holdDelayMs = (it * 1000).roundToInt()))) },
                    valueRange = 0f..1.5f,
                    increment = 0.1f,
                    iconRes = R.drawable.rounded_timer_24,
                    valueFormatter = { if (it <= 0f) "Off" else "%.1fs".format(it) },
                )
            }

            PieSectionLabel("Auto-pause")
            RoundedCardContainer(spacing = 2.dp) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_touch_app_24,
                    title = "Pause in games",
                    description = "Hide handles in games so a wrong swipe doesn't fire the pie",
                    isChecked = s.pauseForGames,
                    onCheckedChange = { save(config.copy(settings = s.copy(pauseForGames = it))) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_local_movies_24,
                    title = "Pause in video",
                    description = "Hide handles while you're watching full-screen video",
                    isChecked = s.pauseForVideo,
                    onCheckedChange = { save(config.copy(settings = s.copy(pauseForVideo = it))) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_tablet_android_24,
                    title = "Pause in landscape",
                    description = "Hide handles when the device is sideways",
                    isChecked = s.pauseInLandscape,
                    onCheckedChange = { save(config.copy(settings = s.copy(pauseInLandscape = it))) },
                )
                IconToggleItem(
                    iconRes = R.drawable.rounded_lock_24,
                    title = "Pause on the lock screen",
                    description = "Hide handles when the screen is locked",
                    isChecked = s.pauseOnLockScreen,
                    onCheckedChange = { save(config.copy(settings = s.copy(pauseOnLockScreen = it))) },
                )
            }

            PieSectionLabel("App exclusions")
            var showExcludedAppsSheet by remember { mutableStateOf(false) }
            RoundedCardContainer(spacing = 2.dp) {
                val count = s.excludedPackages.size
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .clickable {
                            HapticUtil.performVirtualKeyHaptic(view)
                            showExcludedAppsSheet = true
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_apps_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Excluded apps",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (count == 0) "Handles never hide for a specific app" else "$count apps hide the handles",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (count > 0) {
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (showExcludedAppsSheet) {
                AppSelectionSheet(
                    title = "Excluded apps",
                    onDismissRequest = { showExcludedAppsSheet = false },
                    onLoadApps = {
                        s.excludedPackages.map { AppSelection(it, true) }
                    },
                    onSaveApps = { _, apps ->
                        save(
                            config.copy(
                                settings = s.copy(
                                    excludedPackages = apps.filter { it.isEnabled }.map { it.packageName },
                                ),
                            ),
                        )
                    },
                )
            }
        }
    }
}
