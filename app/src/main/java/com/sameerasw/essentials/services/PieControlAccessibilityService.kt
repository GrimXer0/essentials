/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Pie Control
 * File: PieControlAccessibilityService.kt
 * Description: Dedicated AccessibilityService ported from PieneAccessibilityService for edge handles & radial pie overlay.
 */

package com.sameerasw.essentials.services

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.sameerasw.essentials.data.repository.SettingsRepository
import com.sameerasw.essentials.pie.EdgeHandleView
import com.sameerasw.essentials.pie.PieActionExecutor
import com.sameerasw.essentials.pie.PieConfigStore
import com.sameerasw.essentials.pie.PieOverlayView
import com.sameerasw.essentials.pie.PieSliceItem
import com.sameerasw.essentials.pie.PieneConfig
import com.sameerasw.essentials.pie.SliceKind

class PieControlAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "PieControlA11y"

        @Volatile
        var instance: PieControlAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        var previousForegroundPackage: String? = null
            private set

        private val recentSet = LinkedHashSet<String>()

        fun getRecentPackages(): List<String> =
            synchronized(recentSet) {
                recentSet.toList().reversed()
            }

        fun isRunning(): Boolean = instance != null

        fun syncNow() {
            instance?.reloadAndRefresh()
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: SharedPreferences

    private var leftHandle: EdgeHandleView? = null
    private var rightHandle: EdgeHandleView? = null
    private var pieOverlay: PieOverlayView? = null

    private var currentConfig: PieneConfig = PieneConfig()
    private var isFeatureEnabled: Boolean = false
    private var screenReceiverRegistered = false

    private val prefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == SettingsRepository.KEY_PIE_CONTROL_ENABLED ||
                key == SettingsRepository.KEY_PIE_CONTROL_SLICES
            ) {
                reloadAndRefresh()
            }
        }

    private val screenStateReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> removeAllOverlays()
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> refreshOverlaysForCurrentContext()
                }
            }
        }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        if (!screenReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(this, screenStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                screenReceiverRegistered = true
            }
        }

        reloadAndRefresh()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshOverlaysForCurrentContext()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            if (pkg.isBlank() || pkg == "com.android.systemui" || pkg == packageName) return

            val cur = currentForegroundPackage
            if (cur != null && cur != pkg) {
                previousForegroundPackage = cur
            }
            currentForegroundPackage = pkg

            synchronized(recentSet) {
                recentSet.remove(pkg)
                recentSet.add(pkg)
                if (recentSet.size > 12) {
                    val iter = recentSet.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
            }
            refreshOverlaysForCurrentContext()
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        teardownOverlays()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardownOverlays()
        if (::prefs.isInitialized) {
            runCatching { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) }
        }
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun teardownOverlays() {
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenReceiverRegistered = false
        }
        removeAllOverlays()
    }

    internal fun reloadAndRefresh() {
        if (!::prefs.isInitialized) return
        isFeatureEnabled = prefs.getBoolean(SettingsRepository.KEY_PIE_CONTROL_ENABLED, false)
        currentConfig = PieConfigStore.load(this)
        refreshOverlaysForCurrentContext()
        pieOverlay?.updateConfig(currentConfig)
    }

    private fun refreshOverlaysForCurrentContext() {
        if (!isFeatureEnabled) {
            removeAllOverlays()
            return
        }
        val cfg = currentConfig
        if (shouldSuppressForContext(cfg, currentForegroundPackage)) {
            removeAllOverlays()
        } else {
            syncEdgeHandles(cfg)
        }
    }

    private fun getScreenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }

    private fun shouldSuppressForContext(cfg: PieneConfig, fgPkg: String?): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return true
        if (cfg.settings.pauseInLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            return true
        }
        if (cfg.settings.pauseOnLockScreen) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isKeyguardLocked == true) return true
        }
        if (!fgPkg.isNullOrBlank()) {
            if (fgPkg in cfg.settings.excludedPackages) return true
            if (cfg.settings.pauseForGames || cfg.settings.pauseForVideo) {
                val category =
                    runCatching {
                        packageManager.getApplicationInfo(fgPkg, 0).category
                    }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
                if (cfg.settings.pauseForGames && category == ApplicationInfo.CATEGORY_GAME) return true
                if (cfg.settings.pauseForVideo && category == ApplicationInfo.CATEGORY_VIDEO) return true
            }
        }
        return false
    }

    private data class QuadColors(
        val accent: Int,
        val onAccent: Int,
        val surface: Int,
        val onSurface: Int,
    )

    private fun resolveOverlayColors(): QuadColors {
        val isDark =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scheme = if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            QuadColors(
                accent = scheme.primary.toArgb(),
                onAccent = scheme.onPrimary.toArgb(),
                surface = scheme.surfaceContainerHigh.toArgb(),
                onSurface = scheme.onSurface.toArgb(),
            )
        } else {
            if (isDark) {
                QuadColors(
                    accent = Color.parseColor("#F4B8A0"),
                    onAccent = Color.parseColor("#4C2618"),
                    surface = Color.rgb(0x41, 0x32, 0x2D),
                    onSurface = Color.rgb(0xDC, 0xCA, 0xC3),
                )
            } else {
                QuadColors(
                    accent = Color.parseColor("#8F4C33"),
                    onAccent = Color.WHITE,
                    surface = Color.parseColor("#FCEAE3"),
                    onSurface = Color.parseColor("#231916"),
                )
            }
        }
    }

    private fun syncEdgeHandles(cfg: PieneConfig) {
        val colors = resolveOverlayColors()
        if (cfg.handle.leftEdgeEnabled) {
            leftHandle = attachOrUpdateHandle(leftHandle, isRight = false, cfg = cfg, colors = colors)
        } else {
            leftHandle?.let { safeRemoveView(it) }
            leftHandle = null
        }

        if (cfg.handle.rightEdgeEnabled) {
            rightHandle = attachOrUpdateHandle(rightHandle, isRight = true, cfg = cfg, colors = colors)
        } else {
            rightHandle?.let { safeRemoveView(it) }
            rightHandle = null
        }
    }

    private fun attachOrUpdateHandle(
        existing: EdgeHandleView?,
        isRight: Boolean,
        cfg: PieneConfig,
        colors: QuadColors,
    ): EdgeHandleView? {
        val (_, screenH) = getScreenSize()
        val density = resources.displayMetrics.density
        val h = cfg.handle

        val lenDp = if (isRight && !h.sameOnBothSides) h.rightLengthDp else h.lengthDp
        val thickDp = if (isRight && !h.sameOnBothSides) h.rightThicknessDp else h.thicknessDp
        val heightPct = if (isRight && !h.sameOnBothSides) h.rightHeightPercent else h.heightPercent

        val touchWidthPx = (thickDp.coerceAtLeast(24) * density).toInt()
        val heightPx = (lenDp * density).toInt().coerceAtLeast((44 * density).toInt())
        val yOffsetPx =
            ((screenH * (heightPct / 100f)) - heightPx / 2f).toInt()
                .coerceIn(0, (screenH - heightPx).coerceAtLeast(0))

        val flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        val lp =
            WindowManager.LayoutParams(
                touchWidthPx,
                heightPx,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = (if (isRight) Gravity.END else Gravity.START) or Gravity.TOP
                x = 0
                y = yOffsetPx
                screenOrientation = ActivityInfo.SCREEN_ORIENTATION_BEHIND
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

        if (existing != null) {
            existing.updateState(cfg, colors.accent, colors.onSurface)
            val updated =
                runCatching {
                    windowManager.updateViewLayout(existing, lp)
                    true
                }.getOrDefault(false)
            if (updated) return existing
            safeRemoveView(existing)
        }

        val view =
            EdgeHandleView(
                context = this,
                isRightEdge = isRight,
                config = cfg,
                accentColor = colors.accent,
                onSurfaceColor = colors.onSurface,
                onSwipeOpenPie = { rightEdge, rx, ry -> openPieOverlay(rightEdge, rx, ry) },
                onDragUpdate = { rx, ry -> pieOverlay?.handlePointerMove(rx, ry) },
                onDragRelease = { rx, ry -> pieOverlay?.handlePointerUp(rx, ry) },
                onDragCancel = { pieOverlay?.closeAnimated() ?: dismissPieOverlay() },
            )
        return runCatching {
            windowManager.addView(view, lp)
            view
        }.onFailure { err ->
            Log.e(TAG, "Failed to attach EdgeHandleView (isRight=$isRight)", err)
        }.getOrNull()
    }

    private fun openPieOverlay(isRightEdge: Boolean, rawX: Float, rawY: Float) {
        dismissPieOverlay()
        val (screenW, screenH) = getScreenSize()
        val colors = resolveOverlayColors()
        val view =
            PieOverlayView(
                context = this,
                config = currentConfig,
                accentColor = colors.accent,
                onAccentColor = colors.onAccent,
                surfaceColor = colors.surface,
                onSurfaceColor = colors.onSurface,
                onSliceSelected = { slice -> handleSliceExecution(slice) },
                onDismissed = { dismissPieOverlay() },
            )
        val lp =
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                alpha = 1.0f
                screenOrientation = ActivityInfo.SCREEN_ORIENTATION_BEHIND
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        runCatching {
            leftHandle?.setPieOpen(true)
            rightHandle?.setPieOpen(true)
            windowManager.addView(view, lp)
            pieOverlay = view
            view.openAt(isRightEdge, rawX, rawY, screenW, screenH)
        }.onFailure { err ->
            Log.e(TAG, "Failed to add PieOverlayView", err)
            rightHandle?.setPieOpen(false)
            leftHandle?.setPieOpen(false)
        }
    }

    private fun handleSliceExecution(slice: PieSliceItem) {
        if (slice.kind == SliceKind.MODULE || slice.kind == SliceKind.RING) return
        PieActionExecutor.executeSlice(this, slice)
    }

    private fun dismissPieOverlay() {
        pieOverlay?.let { safeRemoveView(it) }
        pieOverlay = null
        leftHandle?.setPieOpen(false)
        rightHandle?.setPieOpen(false)
    }

    private fun removeHandles() {
        leftHandle?.let { safeRemoveView(it) }
        leftHandle = null
        rightHandle?.let { safeRemoveView(it) }
        rightHandle = null
    }

    private fun removeAllOverlays() {
        dismissPieOverlay()
        removeHandles()
    }

    private fun safeRemoveView(view: View) {
        runCatching { windowManager.removeViewImmediate(view) }
    }
}
