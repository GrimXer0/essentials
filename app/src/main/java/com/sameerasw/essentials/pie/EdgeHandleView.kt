package com.sameerasw.essentials.pie

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.view.ViewCompat
import kotlin.math.abs

class EdgeHandleView(
    context: Context,
    val isRightEdge: Boolean,
    private var config: PieneConfig,
    private var accentColor: Int,
    private var onSurfaceColor: Int,
    private val onSwipeOpenPie: (isRightEdge: Boolean, rawX: Float, rawY: Float) -> Unit,
    private val onDragUpdate: (rawX: Float, rawY: Float) -> Unit,
    private val onDragRelease: (rawX: Float, rawY: Float) -> Unit,
    private val onDragCancel: () -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val mainHandler = Handler(Looper.getMainLooper())

    private var downRawX = 0f
    private var downRawY = 0f
    private var pieOpenedForGesture = false
    private var hideWhilePieOpen = false
    private var handleFadeAlpha = 1f
    private var fadeAnimator: android.animation.ValueAnimator? = null
    private var holdRunnable: Runnable? = null

    fun setPieOpen(open: Boolean) {
        if (hideWhilePieOpen == open && (if (open) handleFadeAlpha <= 0.01f else handleFadeAlpha >= 0.99f)) return
        hideWhilePieOpen = open
        fadeAnimator?.cancel()
        val target = if (open) 0f else 1f
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            handleFadeAlpha = target
            invalidate()
            return
        }
        fadeAnimator = android.animation.ValueAnimator.ofFloat(handleFadeAlpha, target).apply {
            duration = if (open) 140L else 180L
            addUpdateListener {
                handleFadeAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val secondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val exclusionRect = Rect()

    fun updateState(newConfig: PieneConfig, newAccent: Int, newOnSurface: Int) {
        this.config = newConfig
        this.accentColor = newAccent
        this.onSurfaceColor = newOnSurface
        invalidate()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        applyGestureExclusion()
    }

    private fun applyGestureExclusion() {
        if (width > 0 && height > 0) {
            exclusionRect.set(0, 0, width, height)
            ViewCompat.setSystemGestureExclusionRects(this, listOf(exclusionRect))
        }
    }

    private fun resolveHandleColor(): Int {
        val h = config.handle
        return when (h.colorMode) {
            HandleColorMode.THEME -> onSurfaceColor
            HandleColorMode.ACCENT -> accentColor
            HandleColorMode.CONTRAST -> Color.WHITE
            HandleColorMode.CUSTOM -> h.customColorArgb.toInt()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        applyGestureExclusion()
        if (handleFadeAlpha <= 0.01f) return

        val h: HandleConfig = config.handle
        val alphaFrac = (h.visibilityPercent / 100f).coerceIn(0f, 1f) * handleFadeAlpha
        if (alphaFrac <= 0.005f) return

        val baseColor = resolveHandleColor()
        val alphaInt = (alphaFrac * 255f).toInt().coerceIn(0, 255)
        val drawColor = Color.argb(
            alphaInt,
            Color.red(baseColor),
            Color.green(baseColor),
            Color.blue(baseColor)
        )
        outlinePaint.color = Color.argb((alphaInt * 0.45f).toInt().coerceIn(10, 120), 0, 0, 0)

        val w = width.toFloat()
        val hh = height.toFloat()
        val thicknessPx = (if (isRightEdge && !h.sameOnBothSides) h.rightThicknessDp else h.thicknessDp) * density
        val marginPx = 2f * density
        val barWidth = thicknessPx.coerceIn(3f * density, w - marginPx)
        val leftX = if (isRightEdge) w - barWidth - marginPx else marginPx
        val rightX = if (isRightEdge) w - marginPx else marginPx + barWidth

        paint.shader = null
        paint.color = drawColor
        paint.style = Paint.Style.FILL

        when (h.shape) {
            HandleShape.PILL -> {
                val rect = RectF(leftX, 4f * density, rightX, hh - 4f * density)
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint)
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, outlinePaint)
            }
            HandleShape.THREAD -> {
                val thinW = (barWidth * 0.48f).coerceAtLeast(2f * density)
                val cx = if (isRightEdge) w - thinW / 2f - marginPx else marginPx + thinW / 2f
                paint.shader = LinearGradient(
                    cx, 0f, cx, hh,
                    intArrayOf(Color.TRANSPARENT, drawColor, drawColor, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.25f, 0.75f, 1f),
                    Shader.TileMode.CLAMP
                )
                val rect = RectF(cx - thinW / 2f, 2f * density, cx + thinW / 2f, hh - 2f * density)
                canvas.drawRoundRect(rect, thinW / 2f, thinW / 2f, paint)
            }
            HandleShape.GLOW -> {
                val edgeX = if (isRightEdge) w else 0f
                val radius = (hh * 0.45f).coerceAtLeast(barWidth * 2.5f)
                paint.shader = RadialGradient(
                    edgeX, hh / 2f, radius,
                    intArrayOf(drawColor, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(edgeX, hh / 2f, radius, paint)
            }
            HandleShape.BEADS -> {
                val count = 5
                val dotR = (barWidth * 0.45f).coerceIn(2.2f * density, 5.5f * density)
                val usableH = hh - 16f * density
                val step = usableH / (count - 1).coerceAtLeast(1)
                val cx = (leftX + rightX) / 2f
                for (i in 0 until count) {
                    val cy = 8f * density + i * step
                    canvas.drawCircle(cx, cy, dotR, paint)
                    canvas.drawCircle(cx, cy, dotR, outlinePaint)
                }
            }
            HandleShape.DROP -> {
                val path = Path()
                val edgeX = if (isRightEdge) w else 0f
                val bulgeX = if (isRightEdge) w - barWidth * 1.6f else barWidth * 1.6f
                path.moveTo(edgeX, 4f * density)
                path.cubicTo(
                    edgeX, hh * 0.28f,
                    bulgeX, hh * 0.30f,
                    bulgeX, hh * 0.50f
                )
                path.cubicTo(
                    bulgeX, hh * 0.70f,
                    edgeX, hh * 0.72f,
                    edgeX, hh - 4f * density
                )
                path.close()
                canvas.drawPath(path, paint)
                canvas.drawPath(path, outlinePaint)
            }
            HandleShape.MOON -> {
                val strokeW = (barWidth * 0.48f).coerceAtLeast(2.2f * density)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeW
                paint.strokeCap = Paint.Cap.ROUND
                val arcR = hh * 0.46f
                val rect = if (isRightEdge) {
                    RectF(w - barWidth * 1.8f, hh / 2f - arcR, w + arcR, hh / 2f + arcR)
                } else {
                    RectF(-arcR, hh / 2f - arcR, barWidth * 1.8f, hh / 2f + arcR)
                }
                val startAngle = if (isRightEdge) 125f else -55f
                canvas.drawArc(rect, startAngle, 110f, false, paint)
            }
            HandleShape.TAB -> {
                val tabW = (barWidth * 1.6f).coerceAtLeast(10f * density)
                val rect = if (isRightEdge) {
                    RectF(w - tabW, 6f * density, w + tabW * 0.5f, hh - 6f * density)
                } else {
                    RectF(-tabW * 0.5f, 6f * density, tabW, hh - 6f * density)
                }
                canvas.drawRoundRect(rect, tabW * 0.45f, tabW * 0.45f, paint)
                canvas.drawRoundRect(rect, tabW * 0.45f, tabW * 0.45f, outlinePaint)

                secondaryPaint.color = Color.argb((alphaInt * 0.65f).toInt(), 30, 20, 16)
                secondaryPaint.strokeWidth = 1.6f * density
                secondaryPaint.strokeCap = Paint.Cap.ROUND
                val gx = if (isRightEdge) w - tabW * 0.45f else tabW * 0.45f
                for (offset in -1..1) {
                    val gy = hh / 2f + offset * 6f * density
                    canvas.drawLine(gx - 2.5f * density, gy, gx + 2.5f * density, gy, secondaryPaint)
                }
            }
            HandleShape.AURORA -> {
                val edgeX = if (isRightEdge) w else 0f
                val radius = (hh * 0.48f).coerceAtLeast(barWidth * 3f)
                paint.shader = RadialGradient(
                    edgeX, hh / 2f, radius,
                    intArrayOf(
                        Color.argb((alphaInt * 0.75f).toInt(), Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(edgeX, hh / 2f, radius, paint)

                paint.shader = null
                paint.color = drawColor
                val rect = RectF(leftX, 6f * density, rightX, hh - 6f * density)
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint)
            }
        }
    }

    private fun pillCenterRawY(): Float {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        return loc[1] + height / 2f
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                pieOpenedForGesture = false

                val delayMs = config.settings.holdDelayMs
                if (delayMs > 0) {
                    holdRunnable?.let { mainHandler.removeCallbacks(it) }
                    val r = Runnable {
                        if (!pieOpenedForGesture) {
                            pieOpenedForGesture = true
                            onSwipeOpenPie(isRightEdge, downRawX, pillCenterRawY())
                        }
                    }
                    holdRunnable = r
                    mainHandler.postDelayed(r, delayMs.toLong())
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                val inwardDx = if (isRightEdge) -dx else dx
                val triggerPx = (touchSlop * 0.45f).coerceAtLeast(6f * density)

                if (!pieOpenedForGesture) {
                    if (inwardDx > triggerPx || (config.settings.holdDelayMs == 0 && abs(dy) > touchSlop * 1.4f && inwardDx > 2f * density)) {
                        holdRunnable?.let { mainHandler.removeCallbacks(it) }
                        pieOpenedForGesture = true
                        onSwipeOpenPie(isRightEdge, event.rawX, pillCenterRawY())
                    }
                } else {
                    onDragUpdate(event.rawX, event.rawY)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                holdRunnable?.let { mainHandler.removeCallbacks(it) }
                if (pieOpenedForGesture) {
                    onDragRelease(event.rawX, event.rawY)
                    pieOpenedForGesture = false
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                holdRunnable?.let { mainHandler.removeCallbacks(it) }
                if (pieOpenedForGesture) {
                    onDragCancel()
                    pieOpenedForGesture = false
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
