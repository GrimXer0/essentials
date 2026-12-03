/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Interaction Features
 * File: PieControlSettingsUI.kt
 * Description: Island-style reorderable cards, Outer Ring & Custom Ring editors, and + ModalBottomSheet with DIY CategoryExpandableSection folders for all Piene slice types.
 */

package com.sameerasw.essentials.ui.features.interaction

import android.graphics.drawable.Drawable
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sameerasw.essentials.R
import com.sameerasw.essentials.pie.ActionCategory
import com.sameerasw.essentials.pie.AppShortcutGroup
import com.sameerasw.essentials.pie.BuiltInAction
import com.sameerasw.essentials.pie.CustomRing
import com.sameerasw.essentials.pie.HoldSliceAction
import com.sameerasw.essentials.pie.InstalledAppInfo
import com.sameerasw.essentials.pie.ModuleType
import com.sameerasw.essentials.pie.NowPlayingCoverMode
import com.sameerasw.essentials.pie.NowPlayingSeekStyle
import com.sameerasw.essentials.pie.NowPlayingSliceMode
import com.sameerasw.essentials.pie.PieAppAndShortcutRepository
import com.sameerasw.essentials.pie.PieCanvasIcons
import com.sameerasw.essentials.pie.PieConfigStore
import com.sameerasw.essentials.pie.PieSliceItem
import com.sameerasw.essentials.pie.PieneConfig
import com.sameerasw.essentials.pie.SliceKind
import com.sameerasw.essentials.pie.SliderKind
import com.sameerasw.essentials.services.PieControlAccessibilityService
import com.sameerasw.essentials.ui.components.CategoryExpandableSection
import com.sameerasw.essentials.ui.core.cards.IconToggleItem
import com.sameerasw.essentials.ui.core.containers.RoundedCardContainer
import com.sameerasw.essentials.ui.core.sheets.EssentialsBottomSheet
import com.sameerasw.essentials.ui.features.display.IslandPriorityActions
import com.sameerasw.essentials.utils.AppUtil
import com.sameerasw.essentials.utils.HapticUtil
import com.sameerasw.essentials.utils.PermissionUtils
import com.sameerasw.essentials.utils.ShellUtils
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private enum class PickerPurpose {
    ADD_SLICE,
    REPLACE_SLICE,
    SET_HOLD_ACTION,
    ADD_RING_ITEM,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PieControlSettingsUI(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var config by remember { mutableStateOf(PieConfigStore.load(context)) }
    var isPieServiceEnabled by remember { mutableStateOf(PermissionUtils.isPieAccessibilityServiceEnabled(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isPieServiceEnabled = PermissionUtils.isPieAccessibilityServiceEnabled(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var isReordering by remember { mutableStateOf(false) }
    var draftSlices by remember { mutableStateOf(config.slices) }

    var pickerPurpose by remember { mutableStateOf<PickerPurpose?>(null) }
    var targetSliceForAction by remember { mutableStateOf<PieSliceItem?>(null) }
    var inspectedSlice by remember { mutableStateOf<PieSliceItem?>(null) }
    var editingRing by remember { mutableStateOf<CustomRing?>(null) }
    var isCreatingNewRing by remember { mutableStateOf(false) }
    var showOuterRingPicker by remember { mutableStateOf(false) }
    var showNowPlayingSheet by remember { mutableStateOf(false) }

    fun saveConfig(updated: PieneConfig) {
        val clean = updated.sanitized()
        config = clean
        draftSlices = clean.slices
        PieConfigStore.save(context, clean)
        PieControlAccessibilityService.syncNow()
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Dedicated PieControlAccessibilityService permission banner
        if (!isPieServiceEnabled) {
            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.rounded_accessibility_new_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pie Control Accessibility Service",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "Pie Control runs in its own dedicated Accessibility Service. Enable \"Pie Control\" in Accessibility Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                PermissionUtils.openAccessibilitySettings(context)
                            },
                        ) {
                            Text("Open Accessibility")
                        }
                        if (ShellUtils.hasPermission(context)) {
                            TextButton(
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    val svc = "${context.packageName}/${PieControlAccessibilityService::class.java.name}"
                                    val cur = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                                    val next = if (cur.isBlank()) svc else if (cur.contains(svc)) cur else "$cur:$svc"
                                    ShellUtils.runCommand(
                                        context,
                                        "settings put secure enabled_accessibility_services '$next'; settings put secure accessibility_enabled 1",
                                        notifyOnError = false,
                                    )
                                    isPieServiceEnabled = true
                                },
                            ) {
                                Text("Enable via Shizuku/Root", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        }

        PieSubPageCards()

        // 1. ACTIVE SLICES SECTION (Island-style cards + Reorder + "+" button)
        Text(
            text = "In the pie (${config.slices.size}/${PieneConfig.MAX_SLICES})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IslandPriorityActions(
                editing = isReordering,
                onStart = {
                    draftSlices = config.slices
                    isReordering = true
                },
                onSave = {
                    saveConfig(config.copy(slices = draftSlices))
                    isReordering = false
                },
                onReset = {
                    saveConfig(config.copy(slices = PieneConfig.defaultSlices(), rings = PieneConfig.defaultRings()))
                    isReordering = false
                },
            )

            Button(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    targetSliceForAction = null
                    pickerPurpose = PickerPurpose.ADD_SLICE
                },
                enabled = config.slices.size < PieneConfig.MAX_SLICES,
                shape = RoundedCornerShape(25.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.rounded_add_24),
                    contentDescription = "Add slice",
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (isReordering) {
            val lazyListState = rememberLazyListState()
            val reorderState =
                rememberReorderableLazyListState(lazyListState) { from, to ->
                    draftSlices =
                        draftSlices.toMutableList().apply {
                            add(to.index, removeAt(from.index))
                        }
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
            val listHeightDp = (draftSlices.size * 72).dp.coerceAtLeast(144.dp)
            LazyColumn(
                state = lazyListState,
                userScrollEnabled = false,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(listHeightDp)
                        .clip(RoundedCornerShape(24.dp)),
            ) {
                items(draftSlices, key = { it.id }) { slice ->
                    val ringIconKey = config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
                    ReorderableItem(reorderState, key = slice.id) { isDragging ->
                        Surface(
                            color = if (isDragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceBright,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SliceLeadingIcon(slice = slice, ringIconKey = ringIconKey)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(slice.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(sliceSubtitleText(slice, config), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(
                                    painter = painterResource(id = R.drawable.rounded_drag_handle_24),
                                    contentDescription = "Drag to reorder",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier =
                                        Modifier
                                            .size(24.dp)
                                            .draggableHandle(
                                                onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                                onDragStopped = { haptics.performHapticFeedback(HapticFeedbackType.GestureEnd) },
                                            ),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                config.slices.forEach { slice ->
                    val ringIconKey = config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceBright)
                                .clickable {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    inspectedSlice = slice
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SliceLeadingIcon(slice = slice, ringIconKey = ringIconKey)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(slice.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(sliceSubtitleText(slice, config), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (slice.kind == SliceKind.RING) {
                            IconButton(
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    config.rings.firstOrNull { it.id == slice.ringId }?.let {
                                        isCreatingNewRing = false
                                        editingRing = it
                                    }
                                },
                            ) {
                                Icon(painter = painterResource(id = R.drawable.rounded_edit_24), contentDescription = "Edit ring", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        } else if (slice.kind == SliceKind.MODULE && slice.module == ModuleType.NOW_PLAYING) {
                            IconButton(
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    showNowPlayingSheet = true
                                },
                            ) {
                                Icon(painter = painterResource(id = R.drawable.rounded_settings_24), contentDescription = "Now playing options", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (config.slices.size > 1) {
                            IconButton(
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    saveConfig(config.copy(slices = config.slices.filterNot { it.id == slice.id }))
                                },
                            ) {
                                Icon(painter = painterResource(id = R.drawable.rounded_close_24), contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // 2. AROUND THE PIE: OUTER RING & SLIDERS
        Text(
            text = "Around the pie",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, top = 4.dp),
        )

        val activeOuterRing = config.rings.firstOrNull { it.id == config.outerRingId } ?: config.rings.firstOrNull()
        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .clickable {
                            HapticUtil.performVirtualKeyHaptic(view)
                            val next = !config.outerRingEnabled
                            saveConfig(config.copy(outerRingEnabled = next, outerRingId = config.outerRingId ?: activeOuterRing?.id))
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painter = painterResource(id = R.drawable.rounded_apps_24), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show outer ring", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        if (config.outerRingEnabled && activeOuterRing != null) "${activeOuterRing.name} · ${activeOuterRing.items.size} buttons" else "Buttons around the slices, a reach past them",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = config.outerRingEnabled,
                    onCheckedChange = { enabled ->
                        HapticUtil.performVirtualKeyHaptic(view)
                        saveConfig(config.copy(outerRingEnabled = enabled, outerRingId = config.outerRingId ?: activeOuterRing?.id))
                    },
                )
            }

            if (config.outerRingEnabled) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceBright)
                            .clickable {
                                HapticUtil.performVirtualKeyHaptic(view)
                                showOuterRingPicker = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painter = painterResource(id = PieCanvasIcons.ringIconRes(activeOuterRing?.iconKey)), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Outer ring group", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(activeOuterRing?.let { "${it.name} · Tap to switch ring" } ?: "Choose a ring", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (activeOuterRing != null) {
                        IconButton(
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                isCreatingNewRing = false
                                editingRing = activeOuterRing
                            },
                        ) {
                            Icon(painter = painterResource(id = R.drawable.rounded_edit_24), contentDescription = "Edit outer ring", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // 3. CUSTOM RINGS (SUB-RINGS & OUTER RING GROUPS)
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Rings (${config.rings.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    isCreatingNewRing = true
                    editingRing = CustomRing(name = "New ring", iconKey = "apps", items = emptyList())
                },
            ) {
                Icon(painter = painterResource(id = R.drawable.rounded_add_24), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New ring")
            }
        }

        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            config.rings.forEach { ring ->
                val inPie = config.slices.any { it.kind == SliceKind.RING && it.ringId == ring.id }
                val isOuter = config.outerRingEnabled && (config.outerRingId == ring.id || (config.outerRingId == null && ring.id == config.rings.firstOrNull()?.id))
                val usage =
                    buildList {
                        add("${ring.items.size} buttons")
                        if (inPie) add("In pie")
                        if (isOuter) add("Outer ring")
                    }.joinToString(" · ")

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceBright)
                            .clickable {
                                HapticUtil.performVirtualKeyHaptic(view)
                                isCreatingNewRing = false
                                editingRing = ring
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painter = painterResource(id = PieCanvasIcons.ringIconRes(ring.iconKey)), contentDescription = ring.name, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ring.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(usage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(painter = painterResource(id = R.drawable.rounded_edit_24), contentDescription = "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // SLICE INSPECTOR SHEET (Hold Action, Replace, Edit Ring, Now Playing options, Remove)
    inspectedSlice?.let { slice ->
        EssentialsBottomSheet(
            onDismissRequest = { inspectedSlice = null },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(slice.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(sliceSubtitleText(slice, config), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                    if (slice.kind == SliceKind.RING) {
                        SheetOptionRow(
                            iconRes = R.drawable.rounded_edit_24,
                            title = "Edit ring buttons",
                            subtitle = "Add, remove and reorder buttons in this ring",
                            onClick = {
                                val r = config.rings.firstOrNull { it.id == slice.ringId }
                                inspectedSlice = null
                                if (r != null) {
                                    isCreatingNewRing = false
                                    editingRing = r
                                }
                            },
                        )
                    }
                    if (slice.kind == SliceKind.MODULE && slice.module == ModuleType.NOW_PLAYING) {
                        SheetOptionRow(
                            iconRes = R.drawable.rounded_music_note_24,
                            title = "Now playing options",
                            subtitle = "Seek bar style & album cover display",
                            onClick = {
                                inspectedSlice = null
                                showNowPlayingSheet = true
                            },
                        )
                    }
                    if (slice.kind != SliceKind.RING && slice.kind != SliceKind.MODULE) {
                        SheetOptionRow(
                            iconRes = R.drawable.rounded_touch_app_24,
                            title = if (slice.hold != null) "Change hold action (${slice.hold.label})" else "Set hold action",
                            subtitle = "Pause on this slice for 0.5s to trigger a second action",
                            onClick = {
                                targetSliceForAction = slice
                                inspectedSlice = null
                                pickerPurpose = PickerPurpose.SET_HOLD_ACTION
                            },
                        )
                        if (slice.hold != null) {
                            SheetOptionRow(
                                iconRes = R.drawable.rounded_close_24,
                                title = "Clear hold action",
                                subtitle = "Remove ${slice.hold.label}",
                                onClick = {
                                    saveConfig(
                                        config.copy(
                                            slices = config.slices.map { if (it.id == slice.id) it.copy(hold = null) else it },
                                        ),
                                    )
                                    inspectedSlice = null
                                },
                            )
                        }
                    }
                    SheetOptionRow(
                        iconRes = R.drawable.rounded_refresh_24,
                        title = "Replace slice",
                        subtitle = "Swap with another action, module, ring, app or shortcut",
                        onClick = {
                            targetSliceForAction = slice
                            inspectedSlice = null
                            pickerPurpose = PickerPurpose.REPLACE_SLICE
                        },
                    )
                    if (config.slices.size > 1) {
                        SheetOptionRow(
                            iconRes = R.drawable.rounded_delete_24,
                            title = "Remove from pie",
                            subtitle = "Delete this slice",
                            onClick = {
                                saveConfig(config.copy(slices = config.slices.filterNot { it.id == slice.id }))
                                inspectedSlice = null
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // OUTER RING PICKER SHEET
    if (showOuterRingPicker) {
        EssentialsBottomSheet(
            onDismissRequest = { showOuterRingPicker = false },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Choose outer ring", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                    config.rings.forEach { ring ->
                        val selected = ring.id == (config.outerRingId ?: config.rings.firstOrNull()?.id)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceBright)
                                    .clickable {
                                        saveConfig(config.copy(outerRingEnabled = true, outerRingId = ring.id))
                                        showOuterRingPicker = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(painter = painterResource(id = PieCanvasIcons.ringIconRes(ring.iconKey)), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ring.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text("${ring.items.size} buttons", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) {
                                Icon(painter = painterResource(id = R.drawable.rounded_check_circle_24), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // NOW PLAYING MODULE CONFIG SHEET
    if (showNowPlayingSheet) {
        EssentialsBottomSheet(
            onDismissRequest = { showNowPlayingSheet = false },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Now playing module", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Seek bar style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NowPlayingSeekStyle.entries.forEach { style ->
                        FilterChip(
                            selected = config.nowPlaying.seekStyle == style,
                            onClick = { saveConfig(config.copy(nowPlaying = config.nowPlaying.copy(seekStyle = style))) },
                            label = { Text(style.label) },
                        )
                    }
                }
                Text("Center hub cover", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NowPlayingCoverMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.nowPlaying.coverMode == mode,
                            onClick = { saveConfig(config.copy(nowPlaying = config.nowPlaying.copy(coverMode = mode))) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Text("Slice display", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NowPlayingSliceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.nowPlaying.sliceMode == mode,
                            onClick = { saveConfig(config.copy(nowPlaying = config.nowPlaying.copy(sliceMode = mode))) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // RING EDITOR SHEET (Name, Icon, Island-style Reorder, + Add Ring Item)
    editingRing?.let { ring ->
        RingEditorSheet(
            ring = ring,
            isNew = isCreatingNewRing,
            canDelete = !isCreatingNewRing && config.rings.size > 1,
            onDismiss = { editingRing = null },
            onAddButtonClick = { updatedDraft ->
                editingRing = updatedDraft
                pickerPurpose = PickerPurpose.ADD_RING_ITEM
            },
            onSave = { savedRing ->
                val exists = config.rings.any { it.id == savedRing.id }
                val updatedRings = if (exists) config.rings.map { if (it.id == savedRing.id) savedRing else it } else config.rings + savedRing
                val updatedSlices =
                    config.slices.map { s ->
                        if (s.kind == SliceKind.RING && s.ringId == savedRing.id) {
                            s.copy(label = savedRing.name, subtitle = "Ring · ${savedRing.items.size} buttons")
                        } else {
                            s
                        }
                    }
                saveConfig(config.copy(rings = updatedRings, slices = updatedSlices))
                editingRing = null
            },
            onDelete = {
                val remainingRings = config.rings.filterNot { it.id == ring.id }
                val remainingSlices = config.slices.filterNot { it.kind == SliceKind.RING && it.ringId == ring.id }
                val nextOuterId = if (config.outerRingId == ring.id) remainingRings.firstOrNull()?.id else config.outerRingId
                saveConfig(config.copy(rings = remainingRings, slices = remainingSlices, outerRingId = nextOuterId))
                editingRing = null
            },
        )
    }

    // "+" SLICE / ITEM SELECTOR BOTTOM SHEET WITH DIY-STYLE EXPANDABLE FOLDERS
    pickerPurpose?.let { purpose ->
        val allowRingsAndModules = purpose == PickerPurpose.ADD_SLICE || purpose == PickerPurpose.REPLACE_SLICE
        PieSlicePickerBottomSheet(
            config = config,
            allowRingsAndModules = allowRingsAndModules,
            title =
                when (purpose) {
                    PickerPurpose.ADD_SLICE -> "Add a slice"
                    PickerPurpose.REPLACE_SLICE -> "Replace slice"
                    PickerPurpose.SET_HOLD_ACTION -> "Select hold action"
                    PickerPurpose.ADD_RING_ITEM -> "Add ring button"
                },
            onDismiss = { pickerPurpose = null },
            onCreateNewRing = {
                pickerPurpose = null
                isCreatingNewRing = true
                editingRing = CustomRing(name = "New ring", iconKey = "apps", items = emptyList())
            },
            onPick = { picked ->
                when (purpose) {
                    PickerPurpose.ADD_SLICE -> {
                        if (config.slices.size < PieneConfig.MAX_SLICES) {
                            saveConfig(config.copy(slices = config.slices + picked))
                        }
                    }
                    PickerPurpose.REPLACE_SLICE -> {
                        val targetId = targetSliceForAction?.id
                        if (targetId != null) {
                            saveConfig(config.copy(slices = config.slices.map { if (it.id == targetId) picked.copy(id = targetId) else it }))
                        }
                    }
                    PickerPurpose.SET_HOLD_ACTION -> {
                        val targetId = targetSliceForAction?.id
                        if (targetId != null) {
                            val hold =
                                HoldSliceAction(
                                    kind = picked.kind,
                                    label = picked.label,
                                    subtitle = picked.subtitle,
                                    action = picked.action,
                                    appPackage = picked.appPackage,
                                    shortcutId = picked.shortcutId,
                                    shortcutIntentUri = picked.shortcutIntentUri,
                                )
                            saveConfig(config.copy(slices = config.slices.map { if (it.id == targetId) it.copy(hold = hold) else it }))
                        }
                    }
                    PickerPurpose.ADD_RING_ITEM -> {
                        val curRing = editingRing
                        if (curRing != null && curRing.items.size < PieneConfig.MAX_RING_ITEMS) {
                            val updatedRing = curRing.copy(items = curRing.items + picked)
                            editingRing = updatedRing
                            if (!isCreatingNewRing) {
                                val updatedRings = config.rings.map { if (it.id == updatedRing.id) updatedRing else it }
                                saveConfig(config.copy(rings = updatedRings))
                            }
                        }
                    }
                }
                pickerPurpose = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RingEditorSheet(
    ring: CustomRing,
    isNew: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onAddButtonClick: (CustomRing) -> Unit,
    onSave: (CustomRing) -> Unit,
    onDelete: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    var name by remember(ring.id) { mutableStateOf(ring.name) }
    var iconKey by remember(ring.id) { mutableStateOf(ring.iconKey) }
    var items by remember(ring.id, ring.items) { mutableStateOf(ring.items) }
    var isReordering by remember { mutableStateOf(false) }

    val iconKeys = listOf("apps", "navigation", "media", "bolt", "shortcut", "calendar", "home", "settings")

    EssentialsBottomSheet(
        onDismissRequest = {
            onSave(ring.copy(name = name.trim().ifBlank { "Ring" }, iconKey = iconKey, items = items))
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (isNew) "New ring" else "Edit ring", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row {
                    if (canDelete) {
                        IconButton(onClick = onDelete) {
                            Icon(painter = painterResource(id = R.drawable.rounded_delete_24), contentDescription = "Delete ring", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    Button(onClick = { onSave(ring.copy(name = name.trim().ifBlank { "Ring" }, iconKey = iconKey, items = items)) }) {
                        Text("Save")
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Ring name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                iconKeys.forEach { key ->
                    val selected = iconKey == key
                    Box(
                        modifier =
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceBright)
                                .clickable { iconKey = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = PieCanvasIcons.ringIconRes(key)),
                            contentDescription = key,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IslandPriorityActions(
                    editing = isReordering,
                    onStart = { isReordering = true },
                    onSave = { isReordering = false },
                    onReset = {
                        PieneConfig.defaultRings().firstOrNull { it.id == ring.id }?.let { items = it.items }
                        isReordering = false
                    },
                )
                Button(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onAddButtonClick(ring.copy(name = name.trim().ifBlank { "Ring" }, iconKey = iconKey, items = items))
                    },
                    enabled = items.size < PieneConfig.MAX_RING_ITEMS,
                    shape = RoundedCornerShape(25.dp),
                ) {
                    Icon(painter = painterResource(id = R.drawable.rounded_add_24), contentDescription = "Add button", modifier = Modifier.size(20.dp))
                }
            }

            if (items.isEmpty()) {
                Text("No buttons in this ring yet. Tap + to add actions, apps, or shortcuts.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            } else if (isReordering) {
                val lazyListState = rememberLazyListState()
                val reorderState =
                    rememberReorderableLazyListState(lazyListState) { from, to ->
                        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    }
                LazyColumn(
                    state = lazyListState,
                    userScrollEnabled = false,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth().height((items.size * 68).dp.coerceAtLeast(120.dp)).clip(RoundedCornerShape(24.dp)),
                ) {
                    items(items, key = { it.id }) { item ->
                        ReorderableItem(reorderState, key = item.id) { isDragging ->
                            Surface(
                                color = if (isDragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceBright,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SliceLeadingIcon(slice = item, ringIconKey = null)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(item.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    Icon(
                                        painter = painterResource(id = R.drawable.rounded_drag_handle_24),
                                        contentDescription = "Drag",
                                        modifier = Modifier.size(22.dp).draggableHandle(),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                    items.forEach { item ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceBright)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SliceLeadingIcon(slice = item, ringIconKey = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (item.subtitle.isNotBlank()) {
                                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { items = items.filterNot { it.id == item.id } }) {
                                Icon(painter = painterResource(id = R.drawable.rounded_close_24), contentDescription = "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PieSlicePickerBottomSheet(
    config: PieneConfig,
    allowRingsAndModules: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onCreateNewRing: () -> Unit,
    onPick: (PieSliceItem) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var searchQuery by remember { mutableStateOf("") }
    val expandedFolders = remember { mutableStateMapOf<String, Boolean>("modules" to true) }
    val expandedAppShortcuts = remember { mutableStateMapOf<String, Boolean>() }

    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var shortcutGroups by remember { mutableStateOf<List<AppShortcutGroup>?>(null) }

    val appsExpanded = expandedFolders["apps"] == true
    val shortcutsExpanded = expandedFolders["shortcuts"] == true

    LaunchedEffect(appsExpanded, searchQuery) {
        if ((appsExpanded || searchQuery.isNotBlank()) && installedApps == null) {
            installedApps = PieAppAndShortcutRepository.getInstalledApps(context)
        }
    }
    LaunchedEffect(shortcutsExpanded, searchQuery) {
        if ((shortcutsExpanded || searchQuery.isNotBlank()) && shortcutGroups == null) {
            shortcutGroups = PieAppAndShortcutRepository.getAppShortcutGroups(context)
        }
    }

    val q = searchQuery.trim().lowercase()

    EssentialsBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search actions, modules, rings, apps & shortcuts") },
                leadingIcon = { Icon(painter = painterResource(id = R.drawable.rounded_search_24), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. MODULES FOLDER
                if (allowRingsAndModules) {
                    val modules =
                        ModuleType.entries.filter {
                            q.isBlank() || it.title.lowercase().contains(q) || it.description.lowercase().contains(q)
                        }
                    if (modules.isNotEmpty()) {
                        val isOpen = q.isNotBlank() || expandedFolders["modules"] == true
                        CategoryExpandableSection(
                            title = "Modules",
                            itemCount = modules.size,
                            isExpanded = isOpen,
                            onToggleExpand = { expandedFolders["modules"] = !isOpen },
                            iconRes = R.drawable.rounded_apps_24,
                        ) {
                            modules.forEach { mod ->
                                PickerActionRow(
                                    iconRes = PieCanvasIcons.moduleIconRes(mod),
                                    title = mod.title,
                                    subtitle = mod.description,
                                    onClick = {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        onPick(
                                            PieSliceItem(
                                                kind = SliceKind.MODULE,
                                                label = mod.title,
                                                subtitle = "Module",
                                                module = mod,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }

                    // 2. RINGS (SUB-RINGS) FOLDER
                    val matchingRings =
                        config.rings.filter {
                            q.isBlank() || it.name.lowercase().contains(q)
                        }
                    if (matchingRings.isNotEmpty() || q.isBlank()) {
                        val isOpen = q.isNotBlank() || expandedFolders["rings"] == true
                        CategoryExpandableSection(
                            title = "Rings (Sub-rings)",
                            itemCount = matchingRings.size,
                            isExpanded = isOpen,
                            onToggleExpand = { expandedFolders["rings"] = !isOpen },
                            iconRes = R.drawable.rounded_refresh_24,
                        ) {
                            matchingRings.forEach { ring ->
                                PickerActionRow(
                                    iconRes = PieCanvasIcons.ringIconRes(ring.iconKey),
                                    title = ring.name,
                                    subtitle = "Ring · ${ring.items.size} buttons",
                                    onClick = {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        onPick(
                                            PieSliceItem(
                                                kind = SliceKind.RING,
                                                label = ring.name,
                                                subtitle = "Ring · ${ring.items.size} buttons",
                                                ringId = ring.id,
                                            ),
                                        )
                                    },
                                )
                            }
                            PickerActionRow(
                                iconRes = R.drawable.rounded_add_24,
                                title = "Create new ring",
                                subtitle = "Build a custom folder ring",
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    onCreateNewRing()
                                },
                            )
                        }
                    }
                }

                // 3. BUILT-IN ACTION FOLDERS (Navigation, Device, Media, Text, Open, Developer)
                ActionCategory.entries.forEach { category ->
                    val actions =
                        BuiltInAction.entries.filter {
                            it.category == category &&
                                (q.isBlank() || it.title.lowercase().contains(q) || it.description.lowercase().contains(q))
                        }
                    if (actions.isNotEmpty()) {
                        val key = "cat_${category.name}"
                        val isOpen = q.isNotBlank() || expandedFolders[key] == true
                        val catIcon =
                            when (category) {
                                ActionCategory.NAVIGATION -> R.drawable.rounded_touch_app_24
                                ActionCategory.DEVICE -> R.drawable.rounded_smartphone_24
                                ActionCategory.MEDIA -> R.drawable.rounded_play_arrow_24
                                ActionCategory.TEXT -> R.drawable.rounded_keyboard_24
                                ActionCategory.OPEN -> R.drawable.rounded_open_in_new_24
                                ActionCategory.DEVELOPER -> R.drawable.rounded_code_24
                            }
                        CategoryExpandableSection(
                            title = category.label,
                            itemCount = actions.size,
                            isExpanded = isOpen,
                            onToggleExpand = { expandedFolders[key] = !isOpen },
                            iconRes = catIcon,
                        ) {
                            actions.forEach { act ->
                                PickerActionRow(
                                    iconRes = PieCanvasIcons.actionIconRes(act),
                                    title = act.title,
                                    subtitle = if (act.needsShell) "${act.description} · Shizuku/Root" else act.description,
                                    onClick = {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        onPick(
                                            PieSliceItem(
                                                kind = SliceKind.ACTION,
                                                label = act.title,
                                                subtitle = act.category.label,
                                                action = act,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                // 4. APPS FOLDER
                val filteredApps =
                    installedApps?.filter {
                        q.isBlank() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                val isAppsOpen = q.isNotBlank() || expandedFolders["apps"] == true
                CategoryExpandableSection(
                    title = "Apps",
                    itemCount = filteredApps?.size ?: 0,
                    isExpanded = isAppsOpen,
                    onToggleExpand = { expandedFolders["apps"] = !isAppsOpen },
                    iconRes = R.drawable.rounded_apps_24,
                ) {
                    if (filteredApps == null) {
                        Text("Loading installed apps…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                    } else {
                        filteredApps.take(80).forEach { app ->
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceBright)
                                        .clickable {
                                            HapticUtil.performVirtualKeyHaptic(view)
                                            onPick(
                                                PieSliceItem(
                                                    kind = SliceKind.APP,
                                                    label = app.label,
                                                    subtitle = "App",
                                                    appPackage = app.packageName,
                                                ),
                                            )
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DrawableCircleAvatar(drawable = app.icon, fallbackRes = R.drawable.rounded_apps_24)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // 5. SHORTCUTS FOLDER
                val filteredShortcutGroups =
                    shortcutGroups?.mapNotNull { group ->
                        val matched =
                            if (q.isBlank() || group.appLabel.lowercase().contains(q)) {
                                group.shortcuts
                            } else {
                                group.shortcuts.filter { it.displayLabel.lowercase().contains(q) }
                            }
                        if (matched.isNotEmpty()) group.copy(shortcuts = matched) else null
                    }
                val isShortcutsOpen = q.isNotBlank() || expandedFolders["shortcuts"] == true
                CategoryExpandableSection(
                    title = "App Shortcuts",
                    itemCount = filteredShortcutGroups?.sumOf { it.shortcuts.size } ?: 0,
                    isExpanded = isShortcutsOpen,
                    onToggleExpand = { expandedFolders["shortcuts"] = !isShortcutsOpen },
                    iconRes = R.drawable.rounded_open_in_new_24,
                ) {
                    if (filteredShortcutGroups == null) {
                        Text("Loading app shortcuts…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                    } else if (filteredShortcutGroups.isEmpty()) {
                        Text("No shortcuts found", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                    } else {
                        filteredShortcutGroups.forEach { group ->
                            val groupExpanded = q.isNotBlank() || expandedAppShortcuts[group.packageName] == true
                            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceBright)) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { expandedAppShortcuts[group.packageName] = !groupExpanded }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DrawableCircleAvatar(drawable = group.appIcon, fallbackRes = R.drawable.rounded_apps_24)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(group.appLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text("${group.shortcuts.size} shortcuts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(painter = painterResource(id = R.drawable.rounded_keyboard_arrow_down_24), contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                                if (groupExpanded) {
                                    group.shortcuts.forEach { sc ->
                                        Row(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                    .clickable {
                                                        HapticUtil.performVirtualKeyHaptic(view)
                                                        onPick(
                                                            PieSliceItem(
                                                                kind = SliceKind.SHORTCUT,
                                                                label = sc.displayLabel,
                                                                subtitle = group.appLabel,
                                                                appPackage = sc.packageName,
                                                                shortcutId = sc.id,
                                                                shortcutIntentUri = sc.intentUri,
                                                            ),
                                                        )
                                                    }
                                                    .padding(start = 32.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            DrawableCircleAvatar(drawable = sc.icon ?: group.appIcon, fallbackRes = R.drawable.rounded_open_in_new_24, sizeDp = 26)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(sc.displayLabel, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PickerActionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    IconToggleItem(
        iconRes = iconRes,
        title = title,
        description = subtitle,
        showToggle = false,
        onClick = onClick,
    )
}

@Composable
private fun SheetOptionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    IconToggleItem(
        iconRes = iconRes,
        title = title,
        description = subtitle,
        showToggle = false,
        onClick = onClick,
    )
}

@Composable
private fun SliceLeadingIcon(
    slice: PieSliceItem,
    ringIconKey: String?,
) {
    val context = LocalContext.current
    if ((slice.kind == SliceKind.APP || slice.kind == SliceKind.SHORTCUT) && !slice.appPackage.isNullOrBlank()) {
        val drawable = remember(slice.appPackage) { PieAppAndShortcutRepository.loadAppIcon(context, slice.appPackage) }
        DrawableCircleAvatar(drawable = drawable, fallbackRes = PieCanvasIcons.sliceIconRes(slice, ringIconKey))
    } else {
        Icon(
            painter = painterResource(id = PieCanvasIcons.sliceIconRes(slice, ringIconKey)),
            contentDescription = slice.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun DrawableCircleAvatar(
    drawable: Drawable?,
    fallbackRes: Int,
    sizeDp: Int = 32,
) {
    val bmp =
        remember(drawable) {
            drawable?.let {
                runCatching { AppUtil.drawableToBitmap(it, 96).asImageBitmap() }.getOrNull()
            }
        }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = Modifier.size(sizeDp.dp).clip(CircleShape),
        )
    } else {
        Icon(
            painter = painterResource(id = fallbackRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size((sizeDp - 6).dp),
        )
    }
}

private fun sliceSubtitleText(slice: PieSliceItem, config: PieneConfig): String {
    val base =
        when (slice.kind) {
            SliceKind.RING -> {
                val r = config.rings.firstOrNull { it.id == slice.ringId }
                if (r != null) "Ring · ${r.items.size} buttons" else "Ring"
            }
            SliceKind.MODULE -> "Module · ${slice.module?.description ?: ""}"
            else -> slice.subtitle.ifBlank { slice.kind.name.lowercase().replaceFirstChar { it.uppercase() } }
        }
    return if (slice.hold != null) "$base · Hold: ${slice.hold.label}" else base
}
