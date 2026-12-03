package com.sameerasw.essentials.pie

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class PieOverlayView(
    context: Context,
    private var config: PieneConfig,
    private val accentColor: Int,
    private val onAccentColor: Int,
    private val surfaceColor: Int,
    private val onSurfaceColor: Int,
    private val onSliceSelected: (PieSliceItem) -> Unit,
    private val onDismissed: () -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private val winLoc = IntArray(2)

    private var isRightEdge = true
    private var rawAnchorY = 0f
    private var fallbackScreenW = 0
    private var fallbackScreenH = 0
    private var anchorX = 0f
    private var anchorY = 0f
    private var openProgress = 1f
    private var openAnimator: ValueAnimator? = null
    private var isClosing = false

    private var hoveredSliceIndex = -1
    private var hoveredOuterRingIndex = -1
    private var isHoldActionActive = false
    private var holdSwitchRunnable: Runnable? = null

    // Per-slice spring physics for snappy selection pop & neighbor bounce-away
    private val sliceSelectPos = FloatArray(10)
    private val sliceSelectVel = FloatArray(10)
    private val sliceNudgePos = FloatArray(10)
    private val sliceNudgeVel = FloatArray(10)
    private var lastHighlightedIdx = -1
    private val subSelectPos = FloatArray(16)
    private val subSelectVel = FloatArray(16)
    private val subNudgePos = FloatArray(16)
    private val subNudgeVel = FloatArray(16)
    private var lastSubHighlightedIdx = -1
    private val l2SelectPos = FloatArray(16)
    private val l2SelectVel = FloatArray(16)
    private val l2NudgePos = FloatArray(16)
    private val l2NudgeVel = FloatArray(16)
    private var lastL2HighlightedIdx = -1
    private var wheelBouncePos = 0f
    private var wheelBounceVel = 0f
    private var lastSpringFrameMs = 0L

    // Two-stage focused sub-ring & multi-level radial module state
    private var focusedRing: CustomRing? = null
    private var focusedModule: ModuleType? = null
    private var focusedModuleNodes: List<PieModuleDataProvider.RadialModuleNode> = emptyList()
    private var prefetchedCalendarNodes: List<PieModuleDataProvider.RadialModuleNode>? = null
    private var focusedNowPlaying: PieModuleDataProvider.NowPlayingSnapshot? = null
    private var focusedSliceIndex = -1
    private var focusedSliceCenterRel = 0f
    private var hoveredRingIndex = -1
    private var hoveredModuleIndex = -1
    private var ringOpenProgress = 0f
    private var ringAnimator: ValueAnimator? = null

    // Level-2 radial sub-ring (e.g. Calendar event -> Directions / Join / Open / Share)
    private var focusedLevel2ParentIndex = -1
    private var focusedLevel2ParentCenterRel = 0f
    private var focusedLevel2Nodes: List<PieModuleDataProvider.RadialModuleNode> = emptyList()
    private var hoveredLevel2Index = -1
    private var level2OpenProgress = 0f
    private var level2Animator: ValueAnimator? = null

    // Now Playing outer curved seek bar state
    private var isSeekingNowPlaying = false
    private var nowPlayingSeekFraction = 0f
    private var lastSeekHapticBucket = -1

    private val hasFocusedOverlay: Boolean
        get() = focusedRing != null || focusedModule != null

    private var activeSlider: SliderSlot? = null
    private var topSliderValue = 0.60f
    private var middleSliderValue = 0.50f
    private var bottomSliderValue = 0.30f
    private var sliderDragStartAngle = 0f
    private var sliderDragStartValue = 0.5f
    private var lastSliderHapticBucket = -1

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sliderFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sliderTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("d EEE", Locale.getDefault())

    private enum class SliderSlot { TOP, MIDDLE, BOTTOM }

    fun updateConfig(newConfig: PieneConfig) {
        this.config = newConfig
        recomputeAnchor()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        openAnimator?.cancel()
        ringAnimator?.cancel()
        level2Animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        recomputeAnchor()
    }

    private fun recomputeAnchor() {
        getLocationOnScreen(winLoc)
        val dm = resources.displayMetrics
        val effW = if (width > 0) width else if (fallbackScreenW > 0) fallbackScreenW else dm.widthPixels
        val effH = if (height > 0) height else if (fallbackScreenH > 0) fallbackScreenH else dm.heightPixels

        val localAnchorY = rawAnchorY - winLoc[1]
        val safeEdgePad = (92f * density).coerceAtMost(effH * 0.20f)
        anchorX = if (isRightEdge) effW.toFloat() else 0f
        anchorY = localAnchorY.coerceIn(safeEdgePad, (effH - safeEdgePad).coerceAtLeast(safeEdgePad))
    }

    fun openAt(rightEdge: Boolean, rawX: Float, rawY: Float, screenW: Int = 0, screenH: Int = 0) {
        isClosing = false
        isRightEdge = rightEdge
        rawAnchorY = rawY
        fallbackScreenW = screenW
        fallbackScreenH = screenH
        recomputeAnchor()

        hoveredSliceIndex = -1
        hoveredOuterRingIndex = -1
        cancelHoldSwitch()
        sliceSelectPos.fill(0f)
        sliceSelectVel.fill(0f)
        sliceNudgePos.fill(0f)
        sliceNudgeVel.fill(0f)
        lastHighlightedIdx = -1
        subSelectPos.fill(0f)
        subSelectVel.fill(0f)
        subNudgePos.fill(0f)
        subNudgeVel.fill(0f)
        lastSubHighlightedIdx = -1
        l2SelectPos.fill(0f)
        l2SelectVel.fill(0f)
        l2NudgePos.fill(0f)
        l2NudgeVel.fill(0f)
        lastL2HighlightedIdx = -1
        wheelBouncePos = 0f
        wheelBounceVel = 0f
        lastSpringFrameMs = SystemClock.uptimeMillis()
        focusedRing = null
        focusedModule = null
        focusedModuleNodes = emptyList()
        focusedNowPlaying = null
        focusedSliceIndex = -1
        hoveredRingIndex = -1
        hoveredModuleIndex = -1
        ringOpenProgress = 0f
        clearLevel2Immediate()
        isSeekingNowPlaying = false
        activeSlider = null
        lastSliderHapticBucket = -1

        // Refresh Calendar events every time the pie menu opens
        prefetchedCalendarNodes = if (config.slices.any { it.kind == SliceKind.MODULE && it.module == ModuleType.CALENDAR }) {
            PieModuleDataProvider.getCalendarNodes(context)
        } else null

        topSliderValue = PieActionExecutor.readSliderFraction(context, config.topSlider)
        middleSliderValue = PieActionExecutor.readSliderFraction(context, config.middleSlider)
        bottomSliderValue = PieActionExecutor.readSliderFraction(context, config.bottomSlider)

        openAnimator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            openProgress = 1f
            invalidate()
        } else {
            openProgress = 0.05f
            val speedScale = (config.look.currentCustomization().motionSpeedPercent / 100f).coerceIn(0.4f, 2f)
            val durationMs = (240f / speedScale).toLong().coerceIn(85L, 460L)
            openAnimator = ValueAnimator.ofFloat(0.05f, 1f).apply {
                duration = durationMs
                interpolator = OvershootInterpolator(1.25f)
                addUpdateListener {
                    openProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        openProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    fun handlePointerMove(rawX: Float, rawY: Float) {
        if (isClosing) return
        getLocationOnScreen(winLoc)
        evaluateHitTest(rawX - winLoc[0], rawY - winLoc[1])
        invalidate()
    }

    fun handlePointerUp(rawX: Float, rawY: Float) {
        if (isClosing) return
        getLocationOnScreen(winLoc)
        evaluateHitTest(rawX - winLoc[0], rawY - winLoc[1])

        // 1. Focused radial module release (Now Playing seek / controls, Calendar events & Level-2 Directions, Recent Apps, Current App)
        if (focusedModule != null) {
            when {
                isSeekingNowPlaying -> {
                    PieModuleDataProvider.seekActiveMedia(context, nowPlayingSeekFraction)
                }
                focusedLevel2Nodes.isNotEmpty() && hoveredLevel2Index in focusedLevel2Nodes.indices -> {
                    val node = focusedLevel2Nodes[hoveredLevel2Index]
                    node.onExecute(context)
                }
                hoveredModuleIndex in focusedModuleNodes.indices -> {
                    val node = focusedModuleNodes[hoveredModuleIndex]
                    node.onExecute(context)
                }
            }
            closeAnimated()
            return
        }

        val activeOuterRing = resolveActiveOuterRing()
        val selectedItem: PieSliceItem? = when {
            activeSlider != null -> null
            focusedRing != null && hoveredRingIndex in (focusedRing?.items?.indices ?: IntRange.EMPTY) -> {
                focusedRing!!.items[hoveredRingIndex]
            }
            focusedRing != null -> null
            activeOuterRing != null && hoveredOuterRingIndex in activeOuterRing.items.indices -> {
                activeOuterRing.items[hoveredOuterRingIndex]
            }
            hoveredSliceIndex in config.slices.indices -> {
                val slice = config.slices[hoveredSliceIndex]
                when {
                    slice.kind == SliceKind.RING -> null
                    slice.kind == SliceKind.MODULE -> null
                    isHoldActionActive && slice.hold != null -> slice.hold.toExecutableSlice()
                    else -> slice
                }
            }
            else -> null
        }

        cancelHoldSwitch()
        if (selectedItem != null) {
            onSliceSelected(selectedItem)
        }
        closeAnimated()
    }

    fun closeAnimated() {
        if (isClosing) return
        isClosing = true
        cancelHoldSwitch()
        openAnimator?.cancel()
        ringAnimator?.cancel()
        level2Animator?.cancel()

        if (!ValueAnimator.areAnimatorsEnabled() || openProgress <= 0.01f) {
            onDismissed()
            return
        }

        val startOpen = openProgress
        val startRing = ringOpenProgress
        val startL2 = level2OpenProgress
        val speedScale = (config.look.currentCustomization().motionSpeedPercent / 100f).coerceIn(0.4f, 2f)
        val durationMs = (175f / speedScale).toLong().coerceIn(60L, 320L)
        openAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = durationMs
            interpolator = AccelerateInterpolator(1.5f)
            addUpdateListener {
                val frac = it.animatedValue as Float
                openProgress = startOpen * frac
                ringOpenProgress = startRing * frac
                level2OpenProgress = startL2 * frac
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    openProgress = 0f
                    ringOpenProgress = 0f
                    level2OpenProgress = 0f
                    onDismissed()
                }
            })
            start()
        }
    }

    private fun cancelHoldSwitch() {
        holdSwitchRunnable?.let { removeCallbacks(it) }
        holdSwitchRunnable = null
        isHoldActionActive = false
    }

    private fun scheduleHoldSwitch(sliceIndex: Int) {
        cancelHoldSwitch()
        val slice = config.slices.getOrNull(sliceIndex) ?: return
        if (slice.hold == null || slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) return
        val r = Runnable {
            if (hoveredSliceIndex == sliceIndex && focusedRing == null && focusedModule == null && activeSlider == null) {
                isHoldActionActive = true
                performTickHaptic(stronger = true)
                invalidate()
            }
        }
        holdSwitchRunnable = r
        postDelayed(r, 500L)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                handlePointerMove(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_UP -> {
                handlePointerUp(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                closeAnimated()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun enterFocusedRing(ring: CustomRing, sliceIdx: Int, sliceCenterRel: Float) {
        if (focusedRing?.id == ring.id) return
        focusedRing = ring
        focusedSliceIndex = sliceIdx
        focusedSliceCenterRel = sliceCenterRel
        hoveredRingIndex = -1
        activeSlider = null

        ringAnimator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ringOpenProgress = 1f
            invalidate()
        } else {
            ringAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 165L
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener {
                    ringOpenProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        ringOpenProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun exitFocusedRing() {
        if (focusedRing == null) return
        ringAnimator?.cancel()
        val collapsingRing = focusedRing
        val collapsingSlice = focusedSliceIndex
        val startRp = ringOpenProgress
        if (!ValueAnimator.areAnimatorsEnabled() || startRp <= 0.05f) {
            focusedRing = null
            focusedSliceIndex = -1
            hoveredRingIndex = -1
            ringOpenProgress = 0f
            invalidate()
            return
        }
        hoveredRingIndex = -1
        ringAnimator = ValueAnimator.ofFloat(startRp, 0f).apply {
            duration = 135L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                ringOpenProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (focusedRing === collapsingRing && focusedSliceIndex == collapsingSlice) {
                        focusedRing = null
                        focusedSliceIndex = -1
                        hoveredRingIndex = -1
                        ringOpenProgress = 0f
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    private fun enterFocusedModule(module: ModuleType, sliceIdx: Int, sliceCenterRel: Float) {
        if (focusedModule == module) return
        focusedRing = null
        focusedModule = module
        focusedSliceIndex = sliceIdx
        focusedSliceCenterRel = sliceCenterRel
        hoveredModuleIndex = -1
        isSeekingNowPlaying = false
        lastSeekHapticBucket = -1
        clearLevel2Immediate()
        activeSlider = null

        when (module) {
            ModuleType.NOW_PLAYING -> {
                val snap = PieModuleDataProvider.getNowPlayingSnapshot(context)
                focusedNowPlaying = snap
                focusedModuleNodes = snap.controls
                nowPlayingSeekFraction = snap.progressFraction
            }
            ModuleType.CALENDAR -> {
                focusedNowPlaying = null
                focusedModuleNodes = prefetchedCalendarNodes ?: PieModuleDataProvider.getCalendarNodes(context)
                prefetchedCalendarNodes = null
            }
            ModuleType.RECENT_APPS -> {
                focusedNowPlaying = null
                focusedModuleNodes = PieModuleDataProvider.getRecentAppNodes(context)
            }
            ModuleType.CURRENT_APP -> {
                focusedNowPlaying = null
                focusedModuleNodes = PieModuleDataProvider.getCurrentAppNodes(context)
            }
            ModuleType.MODES -> {
                focusedNowPlaying = null
                focusedModuleNodes = PieModuleDataProvider.getModesNodes(context, config.hiddenModeIds)
            }
        }

        ringAnimator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ringOpenProgress = 1f
            invalidate()
        } else {
            ringAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 165L
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener {
                    ringOpenProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        ringOpenProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun exitFocusedModule() {
        if (focusedModule == null) return
        ringAnimator?.cancel()
        clearLevel2Immediate()
        isSeekingNowPlaying = false
        val collapsingMod = focusedModule
        val collapsingSlice = focusedSliceIndex
        val startRp = ringOpenProgress
        if (!ValueAnimator.areAnimatorsEnabled() || startRp <= 0.05f) {
            focusedModule = null
            focusedModuleNodes = emptyList()
            focusedNowPlaying = null
            focusedSliceIndex = -1
            hoveredModuleIndex = -1
            ringOpenProgress = 0f
            invalidate()
            return
        }
        hoveredModuleIndex = -1
        ringAnimator = ValueAnimator.ofFloat(startRp, 0f).apply {
            duration = 135L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                ringOpenProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (focusedModule == collapsingMod && focusedSliceIndex == collapsingSlice) {
                        focusedModule = null
                        focusedModuleNodes = emptyList()
                        focusedNowPlaying = null
                        focusedSliceIndex = -1
                        hoveredModuleIndex = -1
                        ringOpenProgress = 0f
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    private fun enterLevel2(parentIdx: Int, parentCenterRel: Float, subNodes: List<PieModuleDataProvider.RadialModuleNode>) {
        if (focusedLevel2ParentIndex == parentIdx && focusedLevel2Nodes.isNotEmpty()) return
        focusedLevel2ParentIndex = parentIdx
        focusedLevel2ParentCenterRel = parentCenterRel
        focusedLevel2Nodes = subNodes
        hoveredLevel2Index = -1
        level2Animator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            level2OpenProgress = 1f
            invalidate()
        } else {
            level2Animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 150L
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener {
                    level2OpenProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        level2OpenProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun clearLevel2Immediate() {
        level2Animator?.cancel()
        focusedLevel2ParentIndex = -1
        focusedLevel2Nodes = emptyList()
        hoveredLevel2Index = -1
        level2OpenProgress = 0f
    }

    private fun computeNodeFanLayout(count: Int, centerRelInput: Float): Triple<Float, Float, Float> {
        val safeCount = count.coerceAtLeast(1)
        val gapDeg = if (safeCount >= 6) 1.6f else 1.8f
        val maxTotalSpan = if (safeCount <= 3) 64f else if (safeCount <= 5) 98f else 132f
        val perTile = (18.2f).coerceAtMost((maxTotalSpan / safeCount) - gapDeg).coerceAtLeast(13.5f)
        val totalSpan = safeCount * perTile + (safeCount - 1) * gapDeg
        val startRel = (centerRelInput - totalSpan / 2f).coerceIn(-88f, 88f - totalSpan)
        return Triple(startRel, perTile, gapDeg)
    }

    private fun hasAnySlider(): Boolean =
        config.topSlider != SliderKind.OFF ||
            config.middleSlider != SliderKind.OFF ||
            config.bottomSlider != SliderKind.OFF

    private fun resolveActiveOuterRing(): CustomRing? {
        if (!config.outerRingEnabled) return null
        val ring = config.rings.firstOrNull { it.id == config.outerRingId }
            ?: config.rings.firstOrNull()
        return ring?.takeIf { it.items.isNotEmpty() }
    }

    private fun computeOuterRingRadii(mainOuterR: Float): Pair<Float, Float> {
        val inner = mainOuterR + 12f * density
        val outer = inner + 52f * density
        return inner to outer
    }

    private fun computeSliderBaseInnerR(mainOuterR: Float): Float {
        return if (resolveActiveOuterRing() != null) {
            computeOuterRingRadii(mainOuterR).second + 10f * density
        } else {
            mainOuterR + 14.5f * density
        }
    }

    private fun computeOuterRadiusPx(): Float = config.look.pieSizeDp * density

    private fun computeInnerRadiusPx(outerR: Float): Float {
        val holeFrac = (config.look.currentCustomization().holePercent / 100f).coerceIn(0.32f, 0.52f)
        return outerR * holeFrac
    }

    private fun computeTotalSpanDeg(): Float = 175f

    private fun computeSliceCenterRel(sliceIndex: Int): Float {
        val count = config.slices.size.coerceAtLeast(1)
        val totalSpan = computeTotalSpanDeg()
        val gapDeg = (config.look.currentCustomization().sliceGapDp * 0.42f).coerceIn(0.6f, 6f)
        val sliceSweep = ((totalSpan / count) - gapDeg).coerceAtLeast(10f)
        val startRel = -totalSpan / 2f
        val relStart = startRel + sliceIndex * (sliceSweep + gapDeg) + gapDeg / 2f
        return relStart + sliceSweep / 2f
    }

    private fun computeFanLayout(ring: CustomRing): Triple<Float, Float, Float> {
        val count = ring.items.size.coerceAtLeast(1)
        val gapDeg = if (count >= 6) 1.6f else 1.8f
        val maxTotalSpan = if (count <= 3) 64f else if (count <= 5) 98f else 132f
        val perTile = (18.2f).coerceAtMost((maxTotalSpan / count) - gapDeg).coerceAtLeast(13.5f)
        val totalSpan = count * perTile + (count - 1) * gapDeg
        val startRel = (focusedSliceCenterRel - totalSpan / 2f).coerceIn(-88f, 88f - totalSpan)
        return Triple(startRel, perTile, gapDeg)
    }

    private fun evaluateHitTest(px: Float, py: Float) {
        val dx = px - anchorX
        val dy = py - anchorY
        val dist = hypot(dx, dy)
        val outerR = computeOuterRadiusPx()
        val innerR = computeInnerRadiusPx(outerR)

        val inwardX = if (isRightEdge) -dx else dx
        val relAngleDeg = Math.toDegrees(atan2(dy.toDouble(), inwardX.toDouble())).toFloat()

        // 1a. If ANY focused radial module is open:
        val mod = focusedModule
        if (mod != null) {
            if (dist < outerR - 8f * density) {
                exitFocusedModule()
                evaluateHitTest(px, py)
                return
            }
            if (dist < outerR + 10f * density) {
                hoveredModuleIndex = -1
                isSeekingNowPlaying = false
                if (focusedLevel2Nodes.isNotEmpty()) clearLevel2Immediate()
                return
            }

            val level1OuterR = outerR + 83f * density
            val flick = config.settings.flickToSelect
            // Level 2A: Now Playing curved outer seek bar
            val seekMaxDist = if (flick) Float.MAX_VALUE else outerR + 140f * density
            if (mod == ModuleType.NOW_PLAYING &&
                config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF &&
                dist >= level1OuterR + 4f * density &&
                dist <= seekMaxDist
            ) {
                isSeekingNowPlaying = true
                hoveredModuleIndex = -1
                val seekCenter = focusedSliceCenterRel.coerceIn(-40f, 40f)
                val seekHalfSpan = 42f
                // Bottom (+seekHalfSpan) = 0%, Top (-seekHalfSpan) = 100% (matching Sensu's 1:28 bottom -> 3:34 top!)
                val frac = (((seekCenter + seekHalfSpan) - relAngleDeg) / (seekHalfSpan * 2f)).coerceIn(0f, 1f)
                nowPlayingSeekFraction = frac
                val bucket = (frac * 18f).toInt()
                if (bucket != lastSeekHapticBucket) {
                    lastSeekHapticBucket = bucket
                    performTickHaptic()
                }
                return
            }
            isSeekingNowPlaying = false

            // Level 2B: Second expandable radial ring (e.g. Calendar event -> Directions / Join / Open / Share)
            if (focusedLevel2Nodes.isNotEmpty()) {
                val l2OuterR = outerR + 148f * density
                if (dist < level1OuterR - 4f * density) {
                    clearLevel2Immediate()
                } else if (!flick && dist > l2OuterR + 8f * density) {
                    hoveredLevel2Index = -1
                    return
                } else {
                    val (l2Start, l2PerTile, l2Gap) = computeNodeFanLayout(
                        focusedLevel2Nodes.size,
                        focusedLevel2ParentCenterRel
                    )
                    val l2Idx = ((relAngleDeg - l2Start) / (l2PerTile + l2Gap)).toInt()
                    val nextL2 = if (l2Idx in focusedLevel2Nodes.indices) l2Idx else -1
                    if (nextL2 != hoveredLevel2Index) {
                        hoveredLevel2Index = nextL2
                        if (nextL2 >= 0) performTickHaptic()
                    }
                    return
                }
            }

            // Level 1 module fan hit-test
            if (!flick && dist > level1OuterR + 8f * density) {
                hoveredModuleIndex = -1
                return
            }
            val (startRel, perTile, gapDeg) = computeNodeFanLayout(focusedModuleNodes.size, focusedSliceCenterRel)
            val step = perTile + gapDeg
            val idx = ((relAngleDeg - startRel) / step).toInt()
            val nextIdx = if (idx in focusedModuleNodes.indices) idx else -1
            if (nextIdx != hoveredModuleIndex) {
                hoveredModuleIndex = nextIdx
                if (nextIdx >= 0) performTickHaptic()
            }

            // Push further outward past Level 1 through a node with subNodes -> open Level 2!
            if (dist >= level1OuterR + 2f * density && nextIdx in focusedModuleNodes.indices) {
                val node = focusedModuleNodes[nextIdx]
                if (node.subNodes.isNotEmpty()) {
                    val parentCenterRel = startRel + nextIdx * step + perTile / 2f
                    enterLevel2(nextIdx, parentCenterRel, node.subNodes)
                }
            }
            return
        }

        // 1b. If ANY focused sub-ring is open:
        val ring = focusedRing
        if (ring != null) {
            // Pull back inward past (outerR - 8dp) into the main wheel -> smoothly return to main wheel!
            if (dist < outerR - 8f * density) {
                exitFocusedRing()
                // Immediately re-evaluate so the main wheel highlights the slice under the thumb right away
                evaluateHitTest(px, py)
                return
            }
            // Hysteresis band right at the outer edge of the enlarged parent wedge
            if (dist < outerR + 10f * density) {
                hoveredRingIndex = -1
                return
            }
            val fanOuterR = outerR + 83f * density
            if (!config.settings.flickToSelect && dist > fanOuterR + 8f * density) {
                hoveredRingIndex = -1
                return
            }
            // In the outer sub-ring fan band -> select & expand hovered tile
            val (startRel, perTile, gapDeg) = computeFanLayout(ring)
            val step = perTile + gapDeg
            val idx = ((relAngleDeg - startRel) / step).toInt()
            val nextRingIdx = if (idx in ring.items.indices) idx else -1
            if (nextRingIdx != hoveredRingIndex) {
                hoveredRingIndex = nextRingIdx
                if (nextRingIdx >= 0) performTickHaptic()
            }
            return
        }

        // 2. If already dragging an outer slider, allow pulling back inward to exit back to the inner ring!
        val bandThicknessPx = config.look.currentCustomization().sliderBandThicknessDp.coerceIn(24, 56) * density
        val sliderBaseInner = computeSliderBaseInnerR(outerR)
        val sliderRingInner = sliderBaseInner - 3.5f * density
        val sliderRingOuter = sliderBaseInner + bandThicknessPx + 14f * density
        val lockedSlider = activeSlider
        if (lockedSlider != null) {
            val sliderExitInner = sliderBaseInner - 9f * density
            if (dist < sliderExitInner) {
                activeSlider = null
                // Fall through so inner ring / main pie immediately highlights under the finger
            } else if (!config.settings.flickToSelect && dist > sliderRingOuter + 10f * density) {
                activeSlider = null
                return
            } else {
                updateSliderFromAngle(lockedSlider, relAngleDeg)
                return
            }
        }

        // 3. Swipe THROUGH a RING or MODULE slice (crossing outward past outerR) -> open focused radial ring!
        if (hoveredSliceIndex in config.slices.indices && dist >= outerR - 2f * density) {
            val hovered = config.slices[hoveredSliceIndex]
            if (hovered.kind == SliceKind.RING) {
                val targetRing = config.rings.firstOrNull { it.id == hovered.ringId }
                if (targetRing != null && targetRing.items.isNotEmpty()) {
                    val centerRel = computeSliceCenterRel(hoveredSliceIndex)
                    enterFocusedRing(targetRing, hoveredSliceIndex, centerRel)
                    evaluateHitTest(px, py)
                    return
                }
            } else if (hovered.kind == SliceKind.MODULE && hovered.module != null) {
                val centerRel = computeSliceCenterRel(hoveredSliceIndex)
                enterFocusedModule(hovered.module, hoveredSliceIndex, centerRel)
                evaluateHitTest(px, py)
                return
            }
        }

        // 3b. Optional Outer Ring (buttons around the slices, a reach past them!)
        val activeOuterRing = resolveActiveOuterRing()
        if (activeOuterRing != null) {
            val (orInner, orOuter) = computeOuterRingRadii(outerR)
            val maxOrDist = if (config.settings.flickToSelect && !hasAnySlider()) Float.MAX_VALUE else orOuter + 6f * density
            if (dist >= orInner - 3f * density && dist <= maxOrDist) {
                val totalSpan = computeTotalSpanDeg()
                val startRel = -totalSpan / 2f
                val step = totalSpan / activeOuterRing.items.size
                val idx = ((relAngleDeg - startRel) / step).toInt()
                val nextIdx = if (idx in activeOuterRing.items.indices) idx else -1
                if (nextIdx != hoveredOuterRingIndex) {
                    hoveredOuterRingIndex = nextIdx
                    if (nextIdx >= 0) performTickHaptic()
                }
                hoveredSliceIndex = -1
                cancelHoldSwitch()
                return
            }
        }
        hoveredOuterRingIndex = -1

        // 4. Outer curved sliders (supports 2-band or 3-band layout + Tap-to-set vs relative drag!)
        val sliderMaxDist = if (config.settings.flickToSelect) Float.MAX_VALUE else sliderRingOuter
        if (hasAnySlider() && dist in sliderRingInner..sliderMaxDist) {
            val hasMiddle = config.middleSlider != SliderKind.OFF
            val pickedSlot: SliderSlot? = if (hasMiddle) {
                when {
                    relAngleDeg < -28f && config.topSlider != SliderKind.OFF -> SliderSlot.TOP
                    relAngleDeg in -28f..28f -> SliderSlot.MIDDLE
                    relAngleDeg > 28f && config.bottomSlider != SliderKind.OFF -> SliderSlot.BOTTOM
                    else -> null
                }
            } else {
                when {
                    relAngleDeg < -2f && config.topSlider != SliderKind.OFF -> SliderSlot.TOP
                    relAngleDeg > 2f && config.bottomSlider != SliderKind.OFF -> SliderSlot.BOTTOM
                    else -> null
                }
            }
            if (pickedSlot != null) {
                activeSlider = pickedSlot
                hoveredSliceIndex = -1
                cancelHoldSwitch()
                sliderDragStartAngle = relAngleDeg
                sliderDragStartValue = when (pickedSlot) {
                    SliderSlot.TOP -> topSliderValue
                    SliderSlot.MIDDLE -> middleSliderValue
                    SliderSlot.BOTTOM -> bottomSliderValue
                }
                if (config.sliderTapToSet) {
                    updateSliderFromAngle(pickedSlot, relAngleDeg)
                }
                return
            }
        }

        // 5. Main pie slices (hovering a RING slice highlights it as "Apps ›" without auto-opening)
        val maxSliceDist = if (config.settings.flickToSelect && !hasAnySlider() && activeOuterRing == null) Float.MAX_VALUE else outerR + 6f * density
        if (dist > innerR * 0.88f && dist <= maxSliceDist) {
            val slices = config.slices
            if (slices.isNotEmpty()) {
                val totalSpan = computeTotalSpanDeg()
                val startRel = -totalSpan / 2f
                val step = totalSpan / slices.size
                val idx = ((relAngleDeg - startRel) / step).toInt()
                val nextIdx = if (idx in slices.indices) idx else -1
                if (nextIdx != hoveredSliceIndex) {
                    hoveredSliceIndex = nextIdx
                    if (nextIdx >= 0) {
                        performTickHaptic()
                        scheduleHoldSwitch(nextIdx)
                    } else {
                        cancelHoldSwitch()
                    }
                }
            }
        } else {
            hoveredSliceIndex = -1
            cancelHoldSwitch()
        }
    }

    private fun updateSliderFromAngle(slot: SliderSlot, relAngleDeg: Float) {
        val hasMiddle = config.middleSlider != SliderKind.OFF
        val (startRel, endRel) = when (slot) {
            SliderSlot.TOP -> if (hasMiddle) (-29.5f to -87.5f) else (-1.8f to -87.5f)
            SliderSlot.MIDDLE -> (26f to -26f)
            SliderSlot.BOTTOM -> if (hasMiddle) (87.5f to 29.5f) else (87.5f to 1.8f)
        }
        val span = endRel - startRel // negative = upward
        val fraction = if (config.sliderTapToSet) {
            ((relAngleDeg - startRel) / span).coerceIn(0f, 1f)
        } else {
            val delta = (relAngleDeg - sliderDragStartAngle) / span
            (sliderDragStartValue + delta).coerceIn(0f, 1f)
        }

        val kind = when (slot) {
            SliderSlot.TOP -> config.topSlider
            SliderSlot.MIDDLE -> config.middleSlider
            SliderSlot.BOTTOM -> config.bottomSlider
        }
        when (slot) {
            SliderSlot.TOP -> topSliderValue = fraction
            SliderSlot.MIDDLE -> middleSliderValue = fraction
            SliderSlot.BOTTOM -> bottomSliderValue = fraction
        }
        PieActionExecutor.writeSliderFraction(context, kind, fraction)

        val bucket = (fraction * 16f).toInt()
        if (bucket != lastSliderHapticBucket) {
            lastSliderHapticBucket = bucket
            performTickHaptic()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cust = config.look.currentCustomization()
        val p = openProgress.coerceIn(0f, 1f)
        val rp = if (hasFocusedOverlay) ringOpenProgress.coerceIn(0f, 1f) else 0f
        val mainVisAlpha = (1f - rp).coerceIn(0f, 1f)

        // Optional backdrop dim (0% by default)
        if (cust.dimPercent > 0) {
            val dimAlpha = ((cust.dimPercent / 100f) * 200f * p).toInt().coerceIn(0, 200)
            if (dimAlpha > 0) {
                bgPaint.color = Color.argb(dimAlpha, 12, 8, 6)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            }
        }

        val rawP = openProgress.coerceAtLeast(0f)
        val scale = when (cust.motionStyle) {
            PieMotionStyle.SCALE -> 0.65f + 0.35f * rawP
            PieMotionStyle.GATHER -> 1.12f - 0.12f * p
            PieMotionStyle.FAN -> 0.85f + 0.15f * rawP
            PieMotionStyle.FADE -> 1f
            else -> 0.90f + 0.10f * rawP
        }
        val outerR = computeOuterRadiusPx() * scale
        val innerR = computeInnerRadiusPx(outerR)
        val baseAlphaMul = if (cust.motionStyle == PieMotionStyle.FADE) p else 1f
        val mainAlphaMul = baseAlphaMul * mainVisAlpha

        val theme = config.look.activeTheme
        val isSolidMerged = theme == PieThemeId.SOLID
        val sliceIdleColor = resolveSliceIdleColor(theme, cust.colorStyle, mainAlphaMul)
        val sliceActiveColor = resolveSliceActiveColor(cust.colorStyle, baseAlphaMul)

        val fanP = (p / 0.78f).coerceIn(0f, 1f)
        val sliderP = ((p - 0.62f) / 0.38f).coerceIn(0f, 1f)

        // Step per-slice & sympathetic wheel spring physics before drawing so every layer bounces in sync!
        val slices = config.slices
        val highlightedIdx = if (hasFocusedOverlay) focusedSliceIndex else hoveredSliceIndex
        val nowMs = SystemClock.uptimeMillis()
        val dt = if (lastSpringFrameMs > 0L) {
            ((nowMs - lastSpringFrameMs) / 1000f).coerceIn(0.001f, 0.032f)
        } else 0.016f
        lastSpringFrameMs = nowMs

        val countSafe = slices.size.coerceAtMost(sliceSelectPos.size)
        if (highlightedIdx != lastHighlightedIdx) {
            if (highlightedIdx >= 0 && !hasFocusedOverlay) {
                for (i in 0 until countSafe) {
                    if (i != highlightedIdx) {
                        val side = if (i < highlightedIdx) -1f else 1f
                        val dist = abs(i - highlightedIdx)
                        if (!isSolidMerged) {
                            sliceNudgeVel[i] += side * 18f
                        }
                        sliceSelectVel[i] -= 2.4f / (1f + 0.25f * (dist - 1))
                    }
                }
                wheelBounceVel += 19f
            }
            lastHighlightedIdx = highlightedIdx
        }

        var springsMoving = false
        val selStiff = 500f
        val selDamp = 19.5f
        val nudgeStiff = 460f
        val nudgeDamp = 18.5f
        for (i in 0 until countSafe) {
            val targetSel = if (i == highlightedIdx) 1f else 0f
            val targetNudge = if (!isSolidMerged && highlightedIdx >= 0 && !hasFocusedOverlay && i != highlightedIdx) {
                if (i < highlightedIdx) -2.7f else 2.7f
            } else 0f

            // Step selection spring
            val fSel = (targetSel - sliceSelectPos[i]) * selStiff - sliceSelectVel[i] * selDamp
            sliceSelectVel[i] += fSel * dt
            sliceSelectPos[i] += sliceSelectVel[i] * dt
            if (abs(targetSel - sliceSelectPos[i]) > 0.002f || abs(sliceSelectVel[i]) > 0.004f) {
                springsMoving = true
            } else {
                sliceSelectPos[i] = targetSel
                sliceSelectVel[i] = 0f
            }

            // Step neighbor bounce spring
            val fNudge = (targetNudge - sliceNudgePos[i]) * nudgeStiff - sliceNudgeVel[i] * nudgeDamp
            sliceNudgeVel[i] += fNudge * dt
            sliceNudgePos[i] += sliceNudgeVel[i] * dt
            if (abs(targetNudge - sliceNudgePos[i]) > 0.005f || abs(sliceNudgeVel[i]) > 0.01f) {
                springsMoving = true
            } else {
                sliceNudgePos[i] = targetNudge
                sliceNudgeVel[i] = 0f
            }
        }

        // Step sympathetic whole-wheel bounce spring (hub, outer ring, outer sliders)
        val fWheel = (0f - wheelBouncePos) * 440f - wheelBounceVel * 18.5f
        wheelBounceVel += fWheel * dt
        wheelBouncePos += wheelBounceVel * dt
        if (abs(wheelBouncePos) > 0.01f || abs(wheelBounceVel) > 0.02f) {
            springsMoving = true
        } else {
            wheelBouncePos = 0f
            wheelBounceVel = 0f
        }

        // Step Level-1 focused module / folder sub-ring spring physics
        val subCount = when {
            focusedModule != null -> focusedModuleNodes.size
            focusedRing != null -> focusedRing!!.items.size
            else -> 0
        }.coerceAtMost(subSelectPos.size)
        val subActiveIdx = when {
            focusedModule != null -> if (focusedLevel2Nodes.isNotEmpty()) focusedLevel2ParentIndex else hoveredModuleIndex
            focusedRing != null -> hoveredRingIndex
            else -> -1
        }
        if (subCount == 0) {
            if (lastSubHighlightedIdx != -1) {
                subSelectPos.fill(0f)
                subSelectVel.fill(0f)
                subNudgePos.fill(0f)
                subNudgeVel.fill(0f)
                lastSubHighlightedIdx = -1
            }
        } else {
            if (subActiveIdx != lastSubHighlightedIdx) {
                if (subActiveIdx >= 0) {
                    for (i in 0 until subCount) {
                        if (i != subActiveIdx) {
                            val side = if (i < subActiveIdx) -1f else 1f
                            val dist = abs(i - subActiveIdx)
                            subNudgeVel[i] += side * 18f
                            subSelectVel[i] -= 2.4f / (1f + 0.25f * (dist - 1))
                        }
                    }
                }
                lastSubHighlightedIdx = subActiveIdx
            }
            for (i in 0 until subCount) {
                val targetSel = if (i == subActiveIdx) 1f else 0f
                val targetNudge = if (subActiveIdx >= 0 && i != subActiveIdx) {
                    if (i < subActiveIdx) -2.7f else 2.7f
                } else 0f

                val fSel = (targetSel - subSelectPos[i]) * selStiff - subSelectVel[i] * selDamp
                subSelectVel[i] += fSel * dt
                subSelectPos[i] += subSelectVel[i] * dt
                if (abs(targetSel - subSelectPos[i]) > 0.002f || abs(subSelectVel[i]) > 0.004f) {
                    springsMoving = true
                } else {
                    subSelectPos[i] = targetSel
                    subSelectVel[i] = 0f
                }

                val fNudge = (targetNudge - subNudgePos[i]) * nudgeStiff - subNudgeVel[i] * nudgeDamp
                subNudgeVel[i] += fNudge * dt
                subNudgePos[i] += subNudgeVel[i] * dt
                if (abs(targetNudge - subNudgePos[i]) > 0.005f || abs(subNudgeVel[i]) > 0.01f) {
                    springsMoving = true
                } else {
                    subNudgePos[i] = targetNudge
                    subNudgeVel[i] = 0f
                }
            }
        }

        // Step Level-2 focused module ring spring physics
        val l2Count = focusedLevel2Nodes.size.coerceAtMost(l2SelectPos.size)
        val l2ActiveIdx = if (l2Count > 0) hoveredLevel2Index else -1
        if (l2Count == 0) {
            if (lastL2HighlightedIdx != -1) {
                l2SelectPos.fill(0f)
                l2SelectVel.fill(0f)
                l2NudgePos.fill(0f)
                l2NudgeVel.fill(0f)
                lastL2HighlightedIdx = -1
            }
        } else {
            if (l2ActiveIdx != lastL2HighlightedIdx) {
                if (l2ActiveIdx >= 0) {
                    for (i in 0 until l2Count) {
                        if (i != l2ActiveIdx) {
                            val side = if (i < l2ActiveIdx) -1f else 1f
                            val dist = abs(i - l2ActiveIdx)
                            l2NudgeVel[i] += side * 18f
                            l2SelectVel[i] -= 2.4f / (1f + 0.25f * (dist - 1))
                        }
                    }
                }
                lastL2HighlightedIdx = l2ActiveIdx
            }
            for (i in 0 until l2Count) {
                val targetSel = if (i == l2ActiveIdx) 1f else 0f
                val targetNudge = if (l2ActiveIdx >= 0 && i != l2ActiveIdx) {
                    if (i < l2ActiveIdx) -2.7f else 2.7f
                } else 0f

                val fSel = (targetSel - l2SelectPos[i]) * selStiff - l2SelectVel[i] * selDamp
                l2SelectVel[i] += fSel * dt
                l2SelectPos[i] += l2SelectVel[i] * dt
                if (abs(targetSel - l2SelectPos[i]) > 0.002f || abs(l2SelectVel[i]) > 0.004f) {
                    springsMoving = true
                } else {
                    l2SelectPos[i] = targetSel
                    l2SelectVel[i] = 0f
                }

                val fNudge = (targetNudge - l2NudgePos[i]) * nudgeStiff - l2NudgeVel[i] * nudgeDamp
                l2NudgeVel[i] += fNudge * dt
                l2NudgePos[i] += l2NudgeVel[i] * dt
                if (abs(targetNudge - l2NudgePos[i]) > 0.005f || abs(l2NudgeVel[i]) > 0.01f) {
                    springsMoving = true
                } else {
                    l2NudgePos[i] = targetNudge
                    l2NudgeVel[i] = 0f
                }
            }
        }
        if (springsMoving && isAttachedToWindow) {
            postInvalidateOnAnimation()
        }

        val wheelPulsePx = (if (activeSlider == null) wheelBouncePos else 0f) * density

        // 0a. Optional Outer Ring drawn behind the fan so it emerges smoothly from behind the expanded fan!
        val activeOuterRing = resolveActiveOuterRing()
        if (activeOuterRing != null && mainAlphaMul > 0.02f && sliderP > 0.01f) {
            val orAlpha = mainAlphaMul * sliderP
            val orIdle = resolveSliceIdleColor(theme, cust.colorStyle, orAlpha)
            val orActive = resolveSliceActiveColor(cust.colorStyle, orAlpha)
            drawOuterRing(canvas, activeOuterRing, outerR + wheelPulsePx * 1.15f, orIdle, orActive, orAlpha, sliderP)
        }

        // 0b. Outer curved sliders drawn BEHIND the fan so they emerge from behind the expanded fan!
        if (hasAnySlider() && mainAlphaMul > 0.02f && sliderP > 0.01f) {
            val sAlpha = mainAlphaMul * sliderP
            val sliderIdle = resolveSliceIdleColor(theme, cust.colorStyle, sAlpha)
            val sliderActive = resolveSliceActiveColor(cust.colorStyle, sAlpha)
            drawOuterSliders(canvas, outerR + wheelPulsePx * 0.9f, sliderIdle, sliderActive, sAlpha, sliderP)
        }

        // 1. Draw main pie slices with full motion choreography!
        if (slices.isNotEmpty()) {
            val fanFrac = when (cust.motionStyle) {
                PieMotionStyle.FAN -> 0.14f + 0.86f * fanP
                PieMotionStyle.SWEEP -> 0.20f + 0.80f * fanP
                else -> 1f
            }
            val totalSpan = computeTotalSpanDeg() * fanFrac
            val gapDeg = if (isSolidMerged) 0f else (cust.sliceGapDp * 0.42f).coerceIn(0.6f, 6f)
            val sliceSweep = ((totalSpan / slices.size) - gapDeg).coerceAtLeast(6f)
            val startRel = -totalSpan / 2f
            val cornerR = cust.cornerRadiusDp * density * (0.4f + 0.6f * fanP)
            val iconSizePx = cust.iconSizeDp * density

            // For Solid theme: draw one merged, seamless half-ring base behind all slices
            if (isSolidMerged && mainAlphaMul > 0.02f && fanP > 0.02f) {
                val baseInner = if (cust.motionStyle == PieMotionStyle.FAN) innerR * (0.45f + 0.55f * fanP) else innerR
                val baseGrow = if (cust.motionStyle == PieMotionStyle.FAN) 0.38f + 0.62f * fanP else 1f
                val baseOuter = baseInner + (outerR - innerR) * baseGrow
                val solidPath = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = baseInner,
                    outerR = baseOuter,
                    startAngleDeg = relToCanvasAngle(startRel, totalSpan),
                    sweepAngleDeg = totalSpan,
                    cornerRadius = cornerR * 1.7f
                )
                slicePaint.color = sliceIdleColor
                canvas.drawPath(solidPath, slicePaint)
                if (cust.bevelEnabled) {
                    borderPaint.color = Color.argb((65 * mainAlphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                    borderPaint.strokeWidth = 1.15f * density
                    canvas.drawPath(solidPath, borderPaint)
                }
            }

            val drawOrder = slices.indices.sortedBy { if (it == highlightedIdx) 1 else 0 }
            val midIndex = (slices.size - 1) / 2f

            drawOrder.forEach { index ->
                val slice = slices[index]
                val isHighlighted = index == highlightedIdx
                if (!isHighlighted && mainAlphaMul <= 0.02f) return@forEach

                // Per-slice staggered animation progress for Ripple, Cascade, Flip, Gather, Sweep
                val sliceP = when (cust.motionStyle) {
                    PieMotionStyle.RIPPLE -> {
                        val distFromMid = abs(index - midIndex) / midIndex.coerceAtLeast(1f)
                        ((fanP - distFromMid * 0.30f) / 0.70f).coerceIn(0f, 1f)
                    }
                    PieMotionStyle.CASCADE -> {
                        val order = index.toFloat() / (slices.size - 1).coerceAtLeast(1)
                        ((fanP - order * 0.35f) / 0.65f).coerceIn(0f, 1f)
                    }
                    PieMotionStyle.FLIP -> {
                        val order = index.toFloat() / (slices.size - 1).coerceAtLeast(1)
                        ((fanP - order * 0.22f) / 0.78f).coerceIn(0f, 1f)
                    }
                    else -> fanP
                }
                if (sliceP <= 0.02f) return@forEach

                val selSpring = if (index < sliceSelectPos.size) sliceSelectPos[index] else if (isHighlighted) 1f else 0f
                val nudgeSpring = if (index < sliceNudgePos.size) sliceNudgePos[index] else 0f
                val baseRelStart = startRel + index * (sliceSweep + gapDeg) + gapDeg / 2f
                val relCenter = baseRelStart + sliceSweep / 2f + nudgeSpring
                val expandAng = when {
                    isHighlighted && hasFocusedOverlay -> 1.9f * selSpring + 5.5f * rp
                    else -> 1.9f * selSpring.coerceAtLeast(-0.15f)
                }
                val flipScale = if (cust.motionStyle == PieMotionStyle.FLIP) (0.25f + 0.75f * sliceP) else 1f
                val effSweep = (sliceSweep + expandAng * 2f) * flipScale
                val relStart = relCenter - effSweep / 2f
                val canvasStart = relToCanvasAngle(relStart, effSweep)

                val gatherOffset = if (cust.motionStyle == PieMotionStyle.GATHER) (1f - sliceP) * 24f * density else 0f
                val radialGrow = when (cust.motionStyle) {
                    PieMotionStyle.FAN -> 0.38f + 0.62f * sliceP
                    PieMotionStyle.RIPPLE, PieMotionStyle.CASCADE -> 0.72f + 0.28f * sliceP
                    else -> 1f
                }

                val activeInwardPull = 2.5f * density * selSpring
                val neighborRecoil = if (!isHighlighted) (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.8f * density else 0f
                val baseInner = when {
                    isHighlighted && hasFocusedOverlay -> (innerR - 4f * density * rp) + gatherOffset
                    cust.motionStyle == PieMotionStyle.FAN -> innerR * (0.45f + 0.55f * sliceP)
                    else -> innerR + gatherOffset
                }
                val effInnerR = (baseInner - activeInwardPull).coerceAtLeast(16f * density)
                val highlightOutward = when {
                    isHighlighted && hasFocusedOverlay -> 11.5f * density * selSpring + 5f * density * rp
                    else -> 11.5f * density * selSpring - neighborRecoil
                }
                val effOuterR = effInnerR + ((outerR + highlightOutward) - baseInner) * radialGrow

                if (!isSolidMerged || isHighlighted) {
                    val edgeCornerR = cornerR * 2.0f
                    val isEdgeAtStart = (isRightEdge && index == slices.lastIndex) || (!isRightEdge && index == 0)
                    val isEdgeAtEnd = (isRightEdge && index == 0) || (!isRightEdge && index == slices.lastIndex)
                    val path = buildRoundedAnnularSector(
                        cx = anchorX,
                        cy = anchorY,
                        innerR = effInnerR,
                        outerR = effOuterR,
                        startAngleDeg = canvasStart,
                        sweepAngleDeg = effSweep,
                        cornerRadius = cornerR,
                        startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                        endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                    )

                    slicePaint.color = if (isHighlighted) sliceActiveColor else sliceIdleColor
                    canvas.drawPath(path, slicePaint)

                    if (cust.bevelEnabled) {
                        borderPaint.color = Color.argb((65 * (if (isHighlighted) 1f else mainAlphaMul)).toInt().coerceIn(0, 255), 255, 255, 255)
                        borderPaint.strokeWidth = 1.15f * density
                        canvas.drawPath(path, borderPaint)
                    }
                }

                val midR = centroidRadius(effInnerR, effOuterR, effSweep)
                val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
                val ix = anchorX + cos(rad).toFloat() * midR
                val iy = anchorY + sin(rad).toFloat() * midR
                val iconTint = if (isHighlighted) onAccentColor else Color.argb(
                    (255 * mainAlphaMul).toInt(),
                    Color.red(onSurfaceColor),
                    Color.green(onSurfaceColor),
                    Color.blue(onSurfaceColor)
                )
                val ringIconKey = if (slice.kind == SliceKind.RING) {
                    config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
                } else null
                val npArt = if (isHighlighted && focusedModule == ModuleType.NOW_PLAYING &&
                    config.nowPlaying.sliceMode == NowPlayingSliceMode.COVER
                ) focusedNowPlaying?.artwork else null
                if (npArt != null) {
                    PieCanvasIcons.drawBitmapClippedRoundedRect(
                        canvas = canvas,
                        bitmap = npArt,
                        cx = ix,
                        cy = iy,
                        size = 42f * density,
                        cornerRadius = 11f * density,
                        alpha = (255 * rp).toInt().coerceIn(0, 255)
                    )
                } else {
                    val effectiveSlice = if (isHighlighted && isHoldActionActive && slice.hold != null) {
                        slice.hold.toExecutableSlice()
                    } else slice
                    val effIconSizePx = iconSizePx * (0.25f + 0.75f * sliceP).coerceIn(0.15f, 1f) * (1f + 0.14f * selSpring)
                    PieCanvasIcons.drawSliceIcon(context, canvas, effectiveSlice, ix, iy, effIconSizePx, iconTint, ringIconKey)
                }

                // Centered radial outward chevron on sub-ring & expandable module slices (only when not already expanded!)
                if ((slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) && !hasFocusedOverlay) {
                    val indR = effOuterR - 11f * density
                    val canvasDeg = relToCanvasCenterAngle(relCenter)
                    val indAngle = Math.toRadians(canvasDeg.toDouble())
                    val bx = anchorX + cos(indAngle).toFloat() * indR
                    val by = anchorY + sin(indAngle).toFloat() * indR
                    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = iconTint
                        style = Paint.Style.STROKE
                        strokeWidth = 1.9f * density
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        alpha = (200 * if (isHighlighted) 1f else mainAlphaMul).toInt()
                    }
                    val s = 3.6f * density
                    canvas.save()
                    canvas.translate(bx, by)
                    canvas.rotate(canvasDeg)
                    // Points outward along +X in local rotated coordinates
                    canvas.drawLine(-s * 0.6f, -s, s * 0.6f, 0f, badgePaint)
                    canvas.drawLine(s * 0.6f, 0f, -s * 0.6f, s, badgePaint)
                    canvas.restore()
                }
            }
        }

        // 2. Center Hub (fades away cleanly when focused sub-ring opens; shows album art for Now Playing if enabled!)
        if (mainAlphaMul > 0.02f) {
            drawCenterHub(canvas, (innerR - 6.5f * density + wheelPulsePx * 0.7f) * (0.4f + 0.6f * fanP), sliceIdleColor, mainAlphaMul * fanP)
        }
        if (focusedModule == ModuleType.NOW_PLAYING &&
            config.nowPlaying.coverMode == NowPlayingCoverMode.IN_CENTER &&
            rp > 0.02f
        ) {
            val art = focusedNowPlaying?.artwork
            val hubR = (innerR - 6.5f * density).coerceAtLeast(36f * density)
            if (art != null) {
                PieCanvasIcons.drawBitmapClippedCircle(
                    canvas = canvas,
                    bitmap = art,
                    cx = anchorX,
                    cy = anchorY,
                    radius = hubR,
                    alpha = (255 * rp).toInt().coerceIn(0, 255)
                )
            }
        }

        // 4a. Focused Sub-Ring App Fan (curves around the enlarged peach parent wedge, selected tile pops on top!)
        val ring = focusedRing
        if (ring != null && ring.items.isNotEmpty() && rp > 0.01f) {
            val fanIdle = resolveSliceIdleColor(theme, cust.colorStyle, rp)
            val fanActive = resolveSliceActiveColor(cust.colorStyle, rp)
            drawFocusedSubRing(canvas, ring, outerR, fanIdle, fanActive, rp)
        }

        // 4b. Focused Radial Module Ring (Now Playing controls + wavy seek bar, Calendar events + Level-2 Directions, Recent Apps, Current App)
        val mod = focusedModule
        if (mod != null && rp > 0.01f) {
            val fanIdle = resolveSliceIdleColor(theme, cust.colorStyle, rp)
            val fanActive = resolveSliceActiveColor(cust.colorStyle, rp)
            drawFocusedModuleRing(canvas, focusedModuleNodes, outerR, fanIdle, fanActive, rp)

            if (mod == ModuleType.NOW_PLAYING && config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF) {
                drawNowPlayingSeekBar(canvas, outerR, fanIdle, fanActive, rp)
            }
            if (focusedLevel2Nodes.isNotEmpty() && level2OpenProgress > 0.01f) {
                val l2Idle = resolveSliceIdleColor(theme, cust.colorStyle, level2OpenProgress)
                val l2Active = resolveSliceActiveColor(cust.colorStyle, level2OpenProgress)
                drawFocusedLevel2Ring(canvas, focusedLevel2Nodes, outerR, l2Idle, l2Active, level2OpenProgress)
            }
        }

        // 5. Floating White Tooltip Pill
        val tooltip = resolveTooltipText()
        if (!tooltip.isNullOrBlank()) {
            drawTooltipPill(canvas, tooltip, outerR, baseAlphaMul)
        }
    }

    private fun drawFocusedModuleRing(
        canvas: Canvas,
        nodes: List<PieModuleDataProvider.RadialModuleNode>,
        mainOuterR: Float,
        idleColor: Int,
        activeColor: Int,
        rp: Float
    ) {
        if (nodes.isEmpty()) return
        val baseInnerR = mainOuterR + 23f * density
        val tileDepth = 60f * density
        val animInnerR = baseInnerR - (1f - rp) * 16f * density
        val animOuterR = animInnerR + tileDepth * (0.75f + 0.25f * rp)

        val (startRel, perTile, gapDeg) = computeNodeFanLayout(nodes.size, focusedSliceCenterRel)
        val cornerR = 16f * density

        val activeIdx = if (focusedLevel2Nodes.isNotEmpty()) focusedLevel2ParentIndex else hoveredModuleIndex
        val drawOrder = nodes.indices.sortedBy { if (it == activeIdx) 1 else 0 }
        drawOrder.forEach { idx ->
            val node = nodes[idx]
            val isHovered = idx == activeIdx
            val selSpring = if (idx < subSelectPos.size) subSelectPos[idx] else if (isHovered) 1f else 0f
            val nudgeSpring = if (idx < subNudgePos.size) subNudgePos[idx] else 0f
            val baseRelStart = startRel + idx * (perTile + gapDeg)
            val relCenter = baseRelStart + perTile / 2f + nudgeSpring

            val expandAng = 1.9f * selSpring.coerceAtLeast(-0.15f)
            val sweep = perTile + expandAng * 2f
            val relStart = relCenter - sweep / 2f
            val canvasStart = relToCanvasAngle(relStart, sweep)

            val neighborRecoil = if (!isHovered) (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.8f * density else 0f
            val effInner = animInnerR - 2.0f * density * selSpring
            val effOuter = animOuterR + 10.5f * density * selSpring - neighborRecoil

            val path = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = effInner,
                outerR = effOuter,
                startAngleDeg = canvasStart,
                sweepAngleDeg = sweep,
                cornerRadius = cornerR
            )

            slicePaint.color = if (isHovered) activeColor else idleColor
            canvas.drawPath(path, slicePaint)

            val midR = centroidRadius(effInner, effOuter, sweep)
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = if (isHovered) onAccentColor else onSurfaceColor
            val iconSize = (26f + 6f * selSpring.coerceAtLeast(-0.1f)) * density
            PieCanvasIcons.drawRadialModuleIcon(context, canvas, node, ix, iy, iconSize, tint)

            // Draw crisp centered radial outward chevron on tiles that expand into a Level-2 ring (e.g. Calendar event with Directions!)
            if (node.subNodes.isNotEmpty()) {
                val chevR = effOuter - 9f * density
                val canvasDeg = relToCanvasCenterAngle(relCenter)
                val cx = anchorX + cos(rad).toFloat() * chevR
                val cy = anchorY + sin(rad).toFloat() * chevR
                val chevPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tint
                    style = Paint.Style.STROKE
                    strokeWidth = 1.8f * density
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    alpha = (210 * rp).toInt().coerceIn(0, 255)
                }
                val s = 3.2f * density
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(canvasDeg)
                canvas.drawLine(-s * 0.6f, -s, s * 0.6f, 0f, chevPaint)
                canvas.drawLine(s * 0.6f, 0f, -s * 0.6f, s, chevPaint)
                canvas.restore()
            }
        }
    }

    private fun drawFocusedLevel2Ring(
        canvas: Canvas,
        nodes: List<PieModuleDataProvider.RadialModuleNode>,
        mainOuterR: Float,
        idleColor: Int,
        activeColor: Int,
        l2p: Float
    ) {
        if (nodes.isEmpty()) return
        val baseInnerR = mainOuterR + 97f * density
        val tileDepth = 56f * density
        val animInnerR = baseInnerR - (1f - l2p) * 14f * density
        val animOuterR = animInnerR + tileDepth * (0.75f + 0.25f * l2p)

        val (startRel, perTile, gapDeg) = computeNodeFanLayout(nodes.size, focusedLevel2ParentCenterRel)
        val cornerR = 15f * density

        val drawOrder = nodes.indices.sortedBy { if (it == hoveredLevel2Index) 1 else 0 }
        drawOrder.forEach { idx ->
            val node = nodes[idx]
            val isHovered = idx == hoveredLevel2Index
            val selSpring = if (idx < l2SelectPos.size) l2SelectPos[idx] else if (isHovered) 1f else 0f
            val nudgeSpring = if (idx < l2NudgePos.size) l2NudgePos[idx] else 0f
            val baseRelStart = startRel + idx * (perTile + gapDeg)
            val relCenter = baseRelStart + perTile / 2f + nudgeSpring

            val expandAng = 1.9f * selSpring.coerceAtLeast(-0.15f)
            val sweep = perTile + expandAng * 2f
            val relStart = relCenter - sweep / 2f
            val canvasStart = relToCanvasAngle(relStart, sweep)

            val neighborRecoil = if (!isHovered) (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.6f * density else 0f
            val effInner = animInnerR - 2.0f * density * selSpring
            val effOuter = animOuterR + 9.5f * density * selSpring - neighborRecoil

            val path = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = effInner,
                outerR = effOuter,
                startAngleDeg = canvasStart,
                sweepAngleDeg = sweep,
                cornerRadius = cornerR
            )

            slicePaint.color = if (isHovered) activeColor else idleColor
            canvas.drawPath(path, slicePaint)

            val midR = centroidRadius(effInner, effOuter, sweep)
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = if (isHovered) onAccentColor else onSurfaceColor
            val iconSize = (24f + 6f * selSpring.coerceAtLeast(-0.1f)) * density
            PieCanvasIcons.drawRadialModuleIcon(context, canvas, node, ix, iy, iconSize, tint)
        }
    }

    private fun drawNowPlayingSeekBar(
        canvas: Canvas,
        mainOuterR: Float,
        idleColor: Int,
        activeColor: Int,
        rp: Float
    ) {
        val seekInnerR = mainOuterR + 95f * density - (1f - rp) * 12f * density
        val seekOuterR = seekInnerR + 36f * density
        val midR = (seekInnerR + seekOuterR) * 0.5f
        val seekCenter = focusedSliceCenterRel.coerceIn(-40f, 40f)
        val halfSpan = 42f
        val startRel = seekCenter - halfSpan
        val sweep = halfSpan * 2f
        val canvasStart = relToCanvasAngle(startRel, sweep)

        // Pill-capped outer seek track
        val trackPath = buildSliderSegmentPath(
            cx = anchorX,
            cy = anchorY,
            innerR = seekInnerR,
            outerR = seekOuterR,
            fromDeg = canvasStart,
            toDeg = canvasStart + sweep,
            pillAtFrom = true,
            pillAtTo = true
        )
        sliderTrackPaint.color = idleColor
        canvas.drawPath(trackPath, sliderTrackPaint)

        val snap = focusedNowPlaying
        val isPlaying = snap?.isPlaying == true
        if (!isSeekingNowPlaying && snap != null && isPlaying && snap.durationMs > 0L) {
            nowPlayingSeekFraction = snap.liveProgressFraction()
        }

        // Track inner rail + wavy or straight progress arc from bottom (+halfSpan) to current fraction
        val trackMarginDeg = 10f
        val fracStartRel = seekCenter + halfSpan - trackMarginDeg // bottom = 0%
        val fracEndRel = seekCenter - halfSpan + trackMarginDeg   // top = 100%
        val curRel = fracStartRel + (fracEndRel - fracStartRel) * nowPlayingSeekFraction

        // Unfilled subtle rail
        val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceColor
            alpha = (75 * rp).toInt().coerceIn(0, 255)
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * density
            strokeCap = Paint.Cap.ROUND
        }
        val railPath = Path()
        val steps = 36
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val rel = fracStartRel + (fracEndRel - fracStartRel) * t
            val rad = Math.toRadians(relToCanvasCenterAngle(rel).toDouble())
            val px = anchorX + cos(rad).toFloat() * midR
            val py = anchorY + sin(rad).toFloat() * midR
            if (i == 0) railPath.moveTo(px, py) else railPath.lineTo(px, py)
        }
        canvas.drawPath(railPath, railPaint)

        // Filled progress arc (Animated wavy sine wave or Straight, matching Sensu's Now Playing!)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = activeColor
            style = Paint.Style.STROKE
            strokeWidth = 3.8f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val isWavy = config.nowPlaying.seekStyle == NowPlayingSeekStyle.WAVY
        val wavePhase = if (isPlaying) (SystemClock.uptimeMillis() / 1000.0) * 5.0 else 0.0
        val fillSteps = (48 * nowPlayingSeekFraction).toInt().coerceAtLeast(2)
        val fillPath = Path()
        for (i in 0..fillSteps) {
            val t = i.toFloat() / fillSteps
            val rel = fracStartRel + (curRel - fracStartRel) * t
            val waveOffset = if (isWavy) {
                val env = sin(t * Math.PI).toFloat()
                val amp = if (isPlaying) 4.2f * density else 1.5f * density
                sin(t * nowPlayingSeekFraction * 24.0 - wavePhase).toFloat() * amp * env
            } else 0f
            val r = midR + waveOffset
            val rad = Math.toRadians(relToCanvasCenterAngle(rel).toDouble())
            val px = anchorX + cos(rad).toFloat() * r
            val py = anchorY + sin(rad).toFloat() * r
            if (i == 0) fillPath.moveTo(px, py) else fillPath.lineTo(px, py)
        }
        canvas.drawPath(fillPath, fillPaint)

        // Crisp radial thumb tick at current seek position
        val curRad = Math.toRadians(relToCanvasCenterAngle(curRel).toDouble())
        val tickHalf = (if (isSeekingNowPlaying) 13f else 10f) * density
        thumbPaint.color = activeColor
        thumbPaint.strokeWidth = 3.6f * density
        canvas.drawLine(
            anchorX + cos(curRad).toFloat() * (midR - tickHalf),
            anchorY + sin(curRad).toFloat() * (midR - tickHalf),
            anchorX + cos(curRad).toFloat() * (midR + tickHalf),
            anchorY + sin(curRad).toFloat() * (midR + tickHalf),
            thumbPaint
        )

        // Bottom elapsed time & top duration labels (updating live while playing or scrubbing!)
        if (snap != null && snap.durationMs > 0L) {
            val posMs = if (isSeekingNowPlaying) {
                (snap.durationMs * nowPlayingSeekFraction).toLong()
            } else {
                snap.livePositionMs()
            }
            val posTxt = PieModuleDataProvider.formatDurationMs(posMs)
            val durTxt = PieModuleDataProvider.formatDurationMs(snap.durationMs)
            textPaint.color = onSurfaceColor
            textPaint.alpha = (210 * rp).toInt().coerceIn(0, 255)
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textPaint.textSize = 10f * density

            val topRad = Math.toRadians(relToCanvasCenterAngle(seekCenter - halfSpan + 3.5f).toDouble())
            canvas.drawText(
                durTxt,
                anchorX + cos(topRad).toFloat() * midR,
                anchorY + sin(topRad).toFloat() * midR + 3.5f * density,
                textPaint
            )
            val botRad = Math.toRadians(relToCanvasCenterAngle(seekCenter + halfSpan - 3.5f).toDouble())
            canvas.drawText(
                posTxt,
                anchorX + cos(botRad).toFloat() * midR,
                anchorY + sin(botRad).toFloat() * midR + 3.5f * density,
                textPaint
            )
        }

        // Keep wave animation and live seek timestamp ticking smoothly while playing
        if (isPlaying && rp > 0.02f && isAttachedToWindow) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawFocusedSubRing(
        canvas: Canvas,
        ring: CustomRing,
        mainOuterR: Float,
        idleColor: Int,
        activeColor: Int,
        rp: Float
    ) {
        val baseInnerR = mainOuterR + 23f * density
        val tileDepth = 60f * density
        val animInnerR = baseInnerR - (1f - rp) * 16f * density
        val animOuterR = animInnerR + tileDepth * (0.75f + 0.25f * rp)

        val (startRel, perTile, gapDeg) = computeFanLayout(ring)
        val cornerR = 16f * density

        // Draw non-hovered tiles first, then hovered tile EXPANDED on top (matching Sensu!)
        val drawOrder = ring.items.indices.sortedBy { if (it == hoveredRingIndex) 1 else 0 }
        drawOrder.forEach { idx ->
            val item = ring.items[idx]
            val isHovered = idx == hoveredRingIndex
            val selSpring = if (idx < subSelectPos.size) subSelectPos[idx] else if (isHovered) 1f else 0f
            val nudgeSpring = if (idx < subNudgePos.size) subNudgePos[idx] else 0f
            val baseRelStart = startRel + idx * (perTile + gapDeg)
            val relCenter = baseRelStart + perTile / 2f + nudgeSpring

            val expandAng = 1.9f * selSpring.coerceAtLeast(-0.15f)
            val sweep = perTile + expandAng * 2f
            val relStart = relCenter - sweep / 2f
            val canvasStart = relToCanvasAngle(relStart, sweep)

            val neighborRecoil = if (!isHovered) (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.8f * density else 0f
            val effInner = animInnerR - 2.0f * density * selSpring
            val effOuter = animOuterR + 10.5f * density * selSpring - neighborRecoil

            val path = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = effInner,
                outerR = effOuter,
                startAngleDeg = canvasStart,
                sweepAngleDeg = sweep,
                cornerRadius = cornerR
            )

            slicePaint.color = if (isHovered) activeColor else idleColor
            canvas.drawPath(path, slicePaint)

            val midR = centroidRadius(effInner, effOuter, sweep)
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = if (isHovered) onAccentColor else onSurfaceColor
            val iconSize = (30f + 6f * selSpring.coerceAtLeast(-0.1f)) * density
            PieCanvasIcons.drawSliceIcon(context, canvas, item, ix, iy, iconSize, tint)
        }
    }

    private fun drawOuterRing(
        canvas: Canvas,
        ring: CustomRing,
        mainOuterR: Float,
        idleColor: Int,
        activeColor: Int,
        alphaMul: Float,
        emergeProgress: Float
    ) {
        val (targetInnerR, targetOuterR) = computeOuterRingRadii(mainOuterR)
        val depth = targetOuterR - targetInnerR
        val hiddenInnerR = (mainOuterR - depth * 0.85f).coerceAtLeast(10f * density)
        val curInnerR = hiddenInnerR + (targetInnerR - hiddenInnerR) * emergeProgress
        val curOuterR = curInnerR + depth * (0.7f + 0.3f * emergeProgress)

        val totalSpan = computeTotalSpanDeg()
        val gapDeg = 1.8f
        val perSweep = ((totalSpan / ring.items.size) - gapDeg).coerceAtLeast(8f)
        val startRel = -totalSpan / 2f
        val cornerR = 13f * density
        val iconSize = (24f * density) * (0.4f + 0.6f * emergeProgress)

        val drawOrder = ring.items.indices.sortedBy { if (it == hoveredOuterRingIndex) 1 else 0 }
        drawOrder.forEach { idx ->
            val item = ring.items[idx]
            val isHovered = idx == hoveredOuterRingIndex
            val relStart = startRel + idx * (perSweep + gapDeg) + gapDeg / 2f
            val relCenter = relStart + perSweep / 2f
            val expandAng = if (isHovered) 1.5f else 0f
            val effSweep = perSweep + expandAng * 2f
            val effStart = relStart - expandAng
            val effInner = if (isHovered) curInnerR - 2f * density else curInnerR
            val effOuter = if (isHovered) curOuterR + 6f * density else curOuterR

            val path = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = effInner,
                outerR = effOuter,
                startAngleDeg = relToCanvasAngle(effStart, effSweep),
                sweepAngleDeg = effSweep,
                cornerRadius = cornerR
            )
            slicePaint.color = if (isHovered) activeColor else idleColor
            canvas.drawPath(path, slicePaint)

            val midR = (effInner + effOuter) * 0.5f
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = if (isHovered) onAccentColor else Color.argb(
                (255 * alphaMul).toInt().coerceIn(0, 255),
                Color.red(onSurfaceColor),
                Color.green(onSurfaceColor),
                Color.blue(onSurfaceColor)
            )
            PieCanvasIcons.drawSliceIcon(context, canvas, item, ix, iy, iconSize, tint)
        }
    }

    private fun drawOuterSliders(
        canvas: Canvas,
        mainOuterR: Float,
        idleColor: Int,
        activeColor: Int,
        alphaMul: Float,
        emergeProgress: Float = 1f
    ) {
        val bandThicknessPx = config.look.currentCustomization().sliderBandThicknessDp.coerceIn(24, 56) * density
        val targetInnerR = computeSliderBaseInnerR(mainOuterR)
        val hiddenInnerR = (targetInnerR - bandThicknessPx * 1.15f).coerceAtLeast(10f * density)
        val sliderInnerR = hiddenInnerR + (targetInnerR - hiddenInnerR) * emergeProgress
        val sliderOuterR = sliderInnerR + bandThicknessPx * (0.65f + 0.35f * emergeProgress)

        sliderTrackPaint.color = idleColor
        sliderFillPaint.color = activeColor
        thumbPaint.color = activeColor
        thumbPaint.strokeWidth = 3.4f * density
        dotPaint.color = activeColor

        val activeIconTint = Color.argb(
            (255 * alphaMul).toInt(),
            Color.red(onAccentColor),
            Color.green(onAccentColor),
            Color.blue(onAccentColor)
        )
        val idleIconTint = Color.argb(
            (255 * alphaMul).toInt(),
            Color.red(onSurfaceColor),
            Color.green(onSurfaceColor),
            Color.blue(onSurfaceColor)
        )

        val hasMiddle = config.middleSlider != SliderKind.OFF
        if (config.topSlider != SliderKind.OFF) {
            drawSingleCurvedSlider(
                canvas = canvas,
                innerR = sliderInnerR,
                outerR = sliderOuterR,
                kind = config.topSlider,
                fraction = topSliderValue,
                startRel = if (hasMiddle) -29.5f else -1.8f,
                endRel = -87.5f,
                activeIconTint = activeIconTint,
                idleIconTint = idleIconTint
            )
        }

        if (hasMiddle) {
            drawSingleCurvedSlider(
                canvas = canvas,
                innerR = sliderInnerR,
                outerR = sliderOuterR,
                kind = config.middleSlider,
                fraction = middleSliderValue,
                startRel = 26f,
                endRel = -26f,
                activeIconTint = activeIconTint,
                idleIconTint = idleIconTint
            )
        }

        if (config.bottomSlider != SliderKind.OFF) {
            drawSingleCurvedSlider(
                canvas = canvas,
                innerR = sliderInnerR,
                outerR = sliderOuterR,
                kind = config.bottomSlider,
                fraction = bottomSliderValue,
                startRel = 87.5f,
                endRel = if (hasMiddle) 29.5f else 1.8f,
                activeIconTint = activeIconTint,
                idleIconTint = idleIconTint
            )
        }
    }

    private fun drawSingleCurvedSlider(
        canvas: Canvas,
        innerR: Float,
        outerR: Float,
        kind: SliderKind,
        fraction: Float,
        startRel: Float,
        endRel: Float,
        activeIconTint: Int,
        idleIconTint: Int
    ) {
        val midR = (innerR + outerR) * 0.5f
        val thickness = outerR - innerR
        val capHalfDeg = Math.toDegrees((thickness * 0.5 / midR.coerceAtLeast(1f))).toFloat()

        val cStartRaw = relToCanvasCenterAngle(startRel)
        val cEndRaw = relToCanvasCenterAngle(endRel)
        val rawSweep = cEndRaw - cStartRaw
        val dir = if (rawSweep >= 0f) 1f else -1f
        val rawAbsSpan = abs(rawSweep).coerceAtLeast(1f)

        // Inset pill centers by capHalfDeg so full pill caps stay strictly inside [startRel, endRel]
        val cStart = cStartRaw + dir * capHalfDeg
        val cEnd = cEndRaw - dir * capHalfDeg
        val clampedFrac = fraction.coerceIn(0f, 1f)

        // Zero value sits at cStartRaw (past the icon!), so at 0% the entire bar is fully dark
        val splitCanvas = cStartRaw + dir * (rawAbsSpan * clampedFrac)
        val gapHalfDeg = 1.8f

        // Start softening the edge roundness earlier and transition more gradually past the icon
        val iconPassSpan = (capHalfDeg * 3.8f).coerceAtMost(rawAbsSpan * 0.55f)
        val fillDistFromRawStart = abs(splitCanvas - cStartRaw)
        val iconProgress = (fillDistFromRawStart / iconPassSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val easedRoundProgress = iconProgress * iconProgress * (3f - 2f * iconProgress)

        val fillEndCanvas = splitCanvas - dir * gapHalfDeg
        val fillSweep = (fillEndCanvas - cStartRaw) * dir
        if (fillSweep > 1.2f) {
            if (iconProgress >= 0.99f) {
                val fillPath = buildSliderSegmentPath(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    fromDeg = cStart,
                    toDeg = fillEndCanvas,
                    pillAtFrom = true,
                    pillAtTo = false
                )
                canvas.drawPath(fillPath, sliderFillPaint)
            } else {
                // Smoothly soften the end-cap roundness near the icon using smoothstep easing
                val edgeCornerR = thickness * (0.14f + 0.34f * easedRoundProgress)
                val innerCornerR = 4.5f * density
                val isStartAtA0 = dir > 0f
                val fillPath = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    startAngleDeg = minOf(cStartRaw, fillEndCanvas),
                    sweepAngleDeg = abs(fillEndCanvas - cStartRaw),
                    cornerRadius = innerCornerR,
                    startEdgeCornerRadius = if (isStartAtA0) edgeCornerR else innerCornerR,
                    endEdgeCornerRadius = if (isStartAtA0) innerCornerR else edgeCornerR
                )
                canvas.drawPath(fillPath, sliderFillPaint)
            }
        }

        val emptyStartCanvas = splitCanvas + dir * gapHalfDeg
        val emptySweep = (cEndRaw - emptyStartCanvas) * dir
        if (emptySweep > 1.2f) {
            val emptyDistFromRawEnd = abs(cEndRaw - splitCanvas)
            val emptyEndProgress = (emptyDistFromRawEnd / iconPassSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val easedEmptyRound = emptyEndProgress * emptyEndProgress * (3f - 2f * emptyEndProgress)

            if (emptyEndProgress >= 0.99f) {
                val emptyPath = buildSliderSegmentPath(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    fromDeg = emptyStartCanvas,
                    toDeg = cEnd,
                    pillAtFrom = false,
                    pillAtTo = true
                )
                canvas.drawPath(emptyPath, sliderTrackPaint)
            } else {
                val edgeCornerR = thickness * (0.14f + 0.34f * easedEmptyRound)
                val innerCornerR = 4.5f * density
                val isEndAtA0 = dir < 0f
                val emptyPath = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    startAngleDeg = minOf(emptyStartCanvas, cEndRaw),
                    sweepAngleDeg = abs(cEndRaw - emptyStartCanvas),
                    cornerRadius = innerCornerR,
                    startEdgeCornerRadius = if (isEndAtA0) edgeCornerR else innerCornerR,
                    endEdgeCornerRadius = if (isEndAtA0) innerCornerR else edgeCornerR
                )
                canvas.drawPath(emptyPath, sliderTrackPaint)
            }

            if (emptySweep > capHalfDeg * 1.15f) {
                val endRad = Math.toRadians(cEnd.toDouble())
                canvas.drawCircle(
                    anchorX + cos(endRad).toFloat() * midR,
                    anchorY + sin(endRad).toFloat() * midR,
                    2.5f * density,
                    dotPaint
                )
            }
        }

        // Thumb tick sits right at splitCanvas (exact outer edge cStartRaw at 0%, cEndRaw at 100%)
        val tickAngle = splitCanvas
        val divRad = Math.toRadians(tickAngle.toDouble())
        val tickInner = innerR - 5.5f * density
        val tickOuter = outerR + 5.5f * density
        canvas.drawLine(
            anchorX + cos(divRad).toFloat() * tickInner,
            anchorY + sin(divRad).toFloat() * tickInner,
            anchorX + cos(divRad).toFloat() * tickOuter,
            anchorY + sin(divRad).toFloat() * tickOuter,
            thumbPaint
        )

        // Icon switches cleanly between light-on-dark and dark-on-accent depending on whether fill covers it
        val iconRad = Math.toRadians(cStart.toDouble())
        val ix = anchorX + cos(iconRad).toFloat() * midR
        val iy = anchorY + sin(iconRad).toFloat() * midR
        val iconTint = if (fillDistFromRawStart >= capHalfDeg * 1.15f) activeIconTint else idleIconTint
        PieCanvasIcons.drawSliderIcon(context, canvas, kind, ix, iy, 20f * density, iconTint)
    }

    private fun buildSliderSegmentPath(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        fromDeg: Float,
        toDeg: Float,
        pillAtFrom: Boolean,
        pillAtTo: Boolean
    ): Path {
        val a0: Float
        val a1: Float
        val roundStart: Boolean
        val roundEnd: Boolean
        if (toDeg >= fromDeg) {
            a0 = fromDeg
            a1 = toDeg
            roundStart = pillAtFrom
            roundEnd = pillAtTo
        } else {
            a0 = toDeg
            a1 = fromDeg
            roundStart = pillAtTo
            roundEnd = pillAtFrom
        }

        val sweep = (a1 - a0).coerceAtLeast(0.5f)
        val midR = (innerR + outerR) * 0.5f
        val pillR = (outerR - innerR) * 0.5f
        val flatCorner = (3.5f * density).coerceAtMost(pillR * 0.45f)
        val flatOuterOff = Math.toDegrees((flatCorner / outerR).toDouble()).toFloat().coerceAtMost(sweep * 0.35f)
        val flatInnerOff = Math.toDegrees((flatCorner / innerR).toDouble()).toFloat().coerceAtMost(sweep * 0.35f)

        val outerRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

        fun pt(r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians(deg.toDouble())
            return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
        }

        val path = Path()
        val outerStart = if (roundStart) a0 else a0 + flatOuterOff
        val outerEnd = if (roundEnd) a1 else a1 - flatOuterOff
        val innerStart = if (roundStart) a0 else a0 + flatInnerOff
        val innerEnd = if (roundEnd) a1 else a1 - flatInnerOff

        val (osX, osY) = pt(outerR, outerStart)
        path.moveTo(osX, osY)

        if (outerEnd > outerStart) {
            path.arcTo(outerRect, outerStart, outerEnd - outerStart, false)
        }

        if (roundEnd) {
            val (cX, cY) = pt(midR, a1)
            val capRect = RectF(cX - pillR, cY - pillR, cX + pillR, cY + pillR)
            path.arcTo(capRect, a1, 180f, false)
        } else {
            val (oCtrlX, oCtrlY) = pt(outerR, a1)
            val (oInX, oInY) = pt(outerR - flatCorner, a1)
            val (iOutX, iOutY) = pt(innerR + flatCorner, a1)
            val (iCtrlX, iCtrlY) = pt(innerR, a1)
            val (iEndX, iEndY) = pt(innerR, innerEnd)
            path.quadTo(oCtrlX, oCtrlY, oInX, oInY)
            path.lineTo(iOutX, iOutY)
            path.quadTo(iCtrlX, iCtrlY, iEndX, iEndY)
        }

        if (innerEnd > innerStart) {
            path.arcTo(innerRect, innerEnd, -(innerEnd - innerStart), false)
        }

        if (roundStart) {
            val (cX, cY) = pt(midR, a0)
            val capRect = RectF(cX - pillR, cY - pillR, cX + pillR, cY + pillR)
            path.arcTo(capRect, a0 + 180f, 180f, false)
        } else {
            val (iCtrlX, iCtrlY) = pt(innerR, a0)
            val (iOutX, iOutY) = pt(innerR + flatCorner, a0)
            val (oInX, oInY) = pt(outerR - flatCorner, a0)
            val (oCtrlX, oCtrlY) = pt(outerR, a0)
            path.quadTo(iCtrlX, iCtrlY, iOutX, iOutY)
            path.lineTo(oInX, oInY)
            path.quadTo(oCtrlX, oCtrlY, osX, osY)
        }

        path.close()
        return path
    }

    private fun drawCenterHub(canvas: Canvas, hubR: Float, bgColor: Int, alphaMul: Float) {
        val r = hubR.coerceAtLeast(36f * density)
        hubPaint.color = bgColor
        canvas.drawCircle(anchorX, anchorY, r, hubPaint)

        val mode = config.look.centerMode
        if (mode == PieCenterMode.EMPTY) return

        val textOffsetX = if (isRightEdge) -r * 0.48f else r * 0.48f
        val tx = anchorX + textOffsetX

        val primaryText: String
        val secondaryText: String
        when (mode) {
            PieCenterMode.CLOCK -> {
                val now = Date()
                primaryText = timeFormat.format(now)
                secondaryText = dateFormat.format(now)
            }
            PieCenterMode.DATE_BATTERY -> {
                val pct = readBatteryPercent()
                primaryText = "$pct%"
                secondaryText = dateFormat.format(Date())
            }
            PieCenterMode.DATE -> {
                val now = Date()
                primaryText = SimpleDateFormat("EEE", Locale.getDefault()).format(now)
                secondaryText = SimpleDateFormat("MMM d", Locale.getDefault()).format(now)
            }
            PieCenterMode.EMPTY -> return
        }

        val primarySize = (r * 0.285f).coerceIn(16f * density, 21f * density)
        val secondarySize = (r * 0.175f).coerceIn(10.5f * density, 13f * density)

        textPaint.color = onSurfaceColor
        textPaint.alpha = (255 * alphaMul).toInt()
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = primarySize
        canvas.drawText(primaryText, tx, anchorY + 1f * density, textPaint)

        textPaint.alpha = (185 * alphaMul).toInt()
        textPaint.typeface = Typeface.DEFAULT
        textPaint.textSize = secondarySize
        canvas.drawText(secondaryText, tx, anchorY + 18f * density, textPaint)
    }

    private fun drawTooltipPill(canvas: Canvas, label: String, outerR: Float, alphaMul: Float) {
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 16f * density
        val textW = textPaint.measureText(label)
        val padH = 22f * density
        val pillW = textW + padH * 2f
        val pillH = 42f * density

        val cx: Float
        val cy: Float
        if (config.settings.centerTooltip) {
            cx = width / 2f
            cy = height / 2f
        } else if (hasFocusedOverlay) {
            // Position cleanly above the focused sub-ring / module wedge & fan (matching Sensu!)
            val ringCenterRad = Math.toRadians(relToCanvasCenterAngle(focusedSliceCenterRel).toDouble())
            val midFanX = anchorX + cos(ringCenterRad).toFloat() * (outerR * 0.85f)
            val midFanY = anchorY + sin(ringCenterRad).toFloat() * (outerR * 0.85f)
            cx = midFanX.coerceIn(pillW / 2f + 16f * density, (width - pillW / 2f - 16f * density).coerceAtLeast(pillW / 2f + 16f * density))
            cy = (midFanY - 122f * density).coerceAtLeast(pillH + 28f * density)
        } else {
            cx = if (isRightEdge) (anchorX - outerR * 0.72f).coerceAtLeast(pillW / 2f + 16f * density)
            else (anchorX + outerR * 0.72f).coerceAtMost(width - pillW / 2f - 16f * density)
            cy = (anchorY - outerR - (if (hasAnySlider()) 76f else 34f) * density).coerceAtLeast(pillH + 28f * density)
        }

        val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
        pillPaint.color = Color.argb((255 * alphaMul).toInt(), 255, 252, 250)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, pillPaint)

        textPaint.color = Color.argb((255 * alphaMul).toInt(), 30, 18, 14)
        canvas.drawText(label, cx, cy + 5.5f * density, textPaint)
    }

    private fun resolveTooltipText(): String? {
        activeSlider?.let { slot ->
            val kind = when (slot) {
                SliderSlot.TOP -> config.topSlider
                SliderSlot.MIDDLE -> config.middleSlider
                SliderSlot.BOTTOM -> config.bottomSlider
            }
            val value = when (slot) {
                SliderSlot.TOP -> topSliderValue
                SliderSlot.MIDDLE -> middleSliderValue
                SliderSlot.BOTTOM -> bottomSliderValue
            }
            return "${kind.label} · ${(value * 100).toInt()}%"
        }
        val mod = focusedModule
        if (mod != null) {
            if (isSeekingNowPlaying) {
                val dur = focusedNowPlaying?.durationMs ?: 0L
                return if (dur > 0L) {
                    val cur = (dur * nowPlayingSeekFraction).toLong()
                    "${PieModuleDataProvider.formatDurationMs(cur)} / ${PieModuleDataProvider.formatDurationMs(dur)}"
                } else {
                    "Seek · ${(nowPlayingSeekFraction * 100).toInt()}%"
                }
            }
            if (focusedLevel2Nodes.isNotEmpty() && hoveredLevel2Index in focusedLevel2Nodes.indices) {
                return focusedLevel2Nodes[hoveredLevel2Index].label
            }
            if (hoveredModuleIndex in focusedModuleNodes.indices) {
                return focusedModuleNodes[hoveredModuleIndex].label
            }
            return if (mod == ModuleType.NOW_PLAYING) {
                focusedNowPlaying?.title?.takeIf { it.isNotBlank() } ?: mod.title
            } else {
                mod.title
            }
        }
        val ring = focusedRing
        if (ring != null) {
            return if (hoveredRingIndex in ring.items.indices) {
                ring.items[hoveredRingIndex].label
            } else {
                ring.name
            }
        }
        val activeOuterRing = resolveActiveOuterRing()
        if (activeOuterRing != null && hoveredOuterRingIndex in activeOuterRing.items.indices) {
            return activeOuterRing.items[hoveredOuterRingIndex].label
        }
        if (hoveredSliceIndex in config.slices.indices) {
            val slice = config.slices[hoveredSliceIndex]
            if (isHoldActionActive && slice.hold != null) {
                return slice.hold.label
            }
            return if (slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) "${slice.label} ›" else slice.label
        }
        return null
    }

    private fun resolveSliceIdleColor(theme: PieThemeId, style: PieColorStyle, alphaMul: Float): Int {
        val base = when (style) {
            PieColorStyle.MONOCHROME -> Color.argb(255, 42, 42, 44)
            else -> Color.argb(255, Color.red(surfaceColor), Color.green(surfaceColor), Color.blue(surfaceColor))
        }
        return Color.argb(
            (Color.alpha(base) * alphaMul).toInt().coerceIn(0, 255),
            Color.red(base),
            Color.green(base),
            Color.blue(base)
        )
    }

    private fun resolveSliceActiveColor(style: PieColorStyle, alphaMul: Float): Int {
        val base = when (style) {
            PieColorStyle.MONOCHROME -> Color.WHITE
            else -> accentColor
        }
        return Color.argb(
            (255 * alphaMul).toInt().coerceIn(0, 255),
            Color.red(base),
            Color.green(base),
            Color.blue(base)
        )
    }

    private fun centroidRadius(innerR: Float, outerR: Float, sweepDeg: Float): Float {
        val denom = (outerR * outerR - innerR * innerR).coerceAtLeast(1f)
        val radialCentroid = (2f / 3f) * (outerR * outerR * outerR - innerR * innerR * innerR) / denom
        val halfRad = Math.toRadians((sweepDeg * 0.5).coerceAtLeast(0.5))
        val angularFactor = (sin(halfRad) / halfRad).toFloat()
        return radialCentroid * angularFactor
    }

    private fun relToCanvasCenterAngle(relDeg: Float): Float =
        if (isRightEdge) 180f - relDeg else relDeg

    private fun relToCanvasAngle(relStartDeg: Float, sweepDeg: Float): Float =
        if (isRightEdge) 180f - (relStartDeg + sweepDeg) else relStartDeg

    private fun buildRoundedAnnularSector(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        cornerRadius: Float,
        startEdgeCornerRadius: Float = cornerRadius,
        endEdgeCornerRadius: Float = cornerRadius
    ): Path {
        val path = Path()
        val radialThickness = (outerR - innerR).coerceAtLeast(4f)
        val sweepRad = Math.toRadians(sweepAngleDeg.toDouble()).toFloat()
        val outerArcLen = (outerR * sweepRad).coerceAtLeast(4f)
        val innerArcLen = (innerR * sweepRad).coerceAtLeast(4f)

        val maxOuterCorner = min(radialThickness * 0.56f, outerArcLen * 0.52f).coerceAtLeast(1.5f)
        val maxInnerCorner = min(radialThickness * 0.44f, innerArcLen * 0.46f).coerceAtLeast(1.5f)

        var outerCr0 = startEdgeCornerRadius.coerceIn(1.5f, maxOuterCorner)
        var innerCr0 = startEdgeCornerRadius.coerceIn(1.5f, maxInnerCorner)
        if (outerCr0 + innerCr0 > radialThickness * 0.94f) {
            val scale = (radialThickness * 0.94f) / (outerCr0 + innerCr0)
            outerCr0 *= scale
            innerCr0 *= scale
        }

        var outerCr1 = endEdgeCornerRadius.coerceIn(1.5f, maxOuterCorner)
        var innerCr1 = endEdgeCornerRadius.coerceIn(1.5f, maxInnerCorner)
        if (outerCr1 + innerCr1 > radialThickness * 0.94f) {
            val scale = (radialThickness * 0.94f) / (outerCr1 + innerCr1)
            outerCr1 *= scale
            innerCr1 *= scale
        }

        var outerAngOff0 = Math.toDegrees((outerCr0 / outerR.coerceAtLeast(1f)).toDouble()).toFloat()
        var outerAngOff1 = Math.toDegrees((outerCr1 / outerR.coerceAtLeast(1f)).toDouble()).toFloat()
        if (outerAngOff0 + outerAngOff1 > sweepAngleDeg * 0.92f) {
            val scale = (sweepAngleDeg * 0.92f) / (outerAngOff0 + outerAngOff1).coerceAtLeast(0.01f)
            outerAngOff0 *= scale
            outerAngOff1 *= scale
        }

        var innerAngOff0 = Math.toDegrees((innerCr0 / innerR.coerceAtLeast(1f)).toDouble()).toFloat()
        var innerAngOff1 = Math.toDegrees((innerCr1 / innerR.coerceAtLeast(1f)).toDouble()).toFloat()
        if (innerAngOff0 + innerAngOff1 > sweepAngleDeg * 0.92f) {
            val scale = (sweepAngleDeg * 0.92f) / (innerAngOff0 + innerAngOff1).coerceAtLeast(0.01f)
            innerAngOff0 *= scale
            innerAngOff1 *= scale
        }

        val a0 = startAngleDeg
        val a1 = startAngleDeg + sweepAngleDeg

        fun pt(r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians(deg.toDouble())
            return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
        }

        val outerRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

        val (sx, sy) = pt(innerR + innerCr0, a0)
        val (o0BeforeX, o0BeforeY) = pt(outerR - outerCr0, a0)
        val (o0CtrlX, o0CtrlY) = pt(outerR, a0)
        val (o0AfterX, o0AfterY) = pt(outerR, a0 + outerAngOff0)

        val (o1CtrlX, o1CtrlY) = pt(outerR, a1)
        val (o1AfterX, o1AfterY) = pt(outerR - outerCr1, a1)

        val (i1BeforeX, i1BeforeY) = pt(innerR + innerCr1, a1)
        val (i1CtrlX, i1CtrlY) = pt(innerR, a1)
        val (i1AfterX, i1AfterY) = pt(innerR, a1 - innerAngOff1)

        val (i0CtrlX, i0CtrlY) = pt(innerR, a0)

        path.moveTo(sx, sy)
        path.lineTo(o0BeforeX, o0BeforeY)
        path.quadTo(o0CtrlX, o0CtrlY, o0AfterX, o0AfterY)
        path.arcTo(outerRect, a0 + outerAngOff0, (sweepAngleDeg - outerAngOff0 - outerAngOff1).coerceAtLeast(0.5f), false)
        path.quadTo(o1CtrlX, o1CtrlY, o1AfterX, o1AfterY)
        path.lineTo(i1BeforeX, i1BeforeY)
        path.quadTo(i1CtrlX, i1CtrlY, i1AfterX, i1AfterY)
        path.arcTo(innerRect, a1 - innerAngOff1, -(sweepAngleDeg - innerAngOff0 - innerAngOff1).coerceAtLeast(0.5f), false)
        path.quadTo(i0CtrlX, i0CtrlY, sx, sy)
        path.close()
        return path
    }

    private fun readBatteryPercent(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) (level * 100 / scale) else 100
    }

    private var lastHapticMs = 0L

    private fun performTickHaptic(stronger: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticMs < 35L) return
        lastHapticMs = now

        if (config.settings.hapticFeedback && isSystemHapticEnabled()) {
            val strength = config.settings.hapticStrength
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            var vibrated = false
            if (vibrator != null && vibrator.hasVibrator()) {
                val effect: VibrationEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val scale = when (strength) {
                        HapticStrength.LIGHT -> if (stronger) 0.50f else 0.32f
                        HapticStrength.MEDIUM -> if (stronger) 0.78f else 0.58f
                        HapticStrength.STRONG -> if (stronger) 1.0f else 0.85f
                    }
                    val primitive = if (stronger) {
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    } else {
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    }
                    if (vibrator.areAllPrimitivesSupported(primitive)) {
                        VibrationEffect.startComposition()
                            .addPrimitive(primitive, scale)
                            .compose()
                    } else {
                        val dur = when (strength) {
                            HapticStrength.LIGHT -> if (stronger) 14L else 8L
                            HapticStrength.MEDIUM -> if (stronger) 22L else 14L
                            HapticStrength.STRONG -> if (stronger) 32L else 22L
                        }
                        val amp = when (strength) {
                            HapticStrength.LIGHT -> if (stronger) 105 else 65
                            HapticStrength.MEDIUM -> if (stronger) 185 else 130
                            HapticStrength.STRONG -> if (stronger) 255 else 210
                        }
                        VibrationEffect.createOneShot(dur, amp)
                    }
                } else {
                    VibrationEffect.createPredefined(
                        if (stronger) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
                    )
                }

                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        // USAGE_TOUCH ensures Android 13–16 allows overlay haptics AND obeys system touch intensity!
                        val attrs = VibrationAttributes.Builder()
                            .setUsage(VibrationAttributes.USAGE_TOUCH)
                            .build()
                        vibrator.vibrate(effect, attrs)
                    } else {
                        vibrator.vibrate(effect)
                    }
                    vibrated = true
                }
            }

            if (!vibrated) {
                performHapticFeedback(
                    if (stronger) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK
                )
            }
        }

        val soundMode = config.look.soundMode
        if (soundMode != PieSoundMode.OFF) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            when (soundMode) {
                PieSoundMode.CLICK, PieSoundMode.KEYS -> playSoundEffect(SoundEffectConstants.CLICK)
                PieSoundMode.TILE -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.45f)
                PieSoundMode.PEBBLE -> am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.30f)
                PieSoundMode.GLASS -> am?.playSoundEffect(AudioManager.FX_FOCUS_NAVIGATION_UP, 0.40f)
                PieSoundMode.NOIR -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_DELETE, 0.35f)
                PieSoundMode.WOOD -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_SPACEBAR, 0.45f)
                PieSoundMode.CLAY -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_RETURN, 0.35f)
                PieSoundMode.MATERIAL -> am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.45f)
                PieSoundMode.SOFT -> am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.35f)
                PieSoundMode.BUBBLE -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.30f)
                PieSoundMode.OFF -> Unit
            }
        }
    }

    private fun isSystemHapticEnabled(): Boolean {
        return runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        }.getOrDefault(true)
    }
}
