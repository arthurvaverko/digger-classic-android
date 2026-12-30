package com.diggerclassic.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/**
 * Fullscreen landscape renderer for the authentic 640x400 Digger Remastered
 * framebuffer with crisp nearest-neighbor scaling, zero-latency visual + haptic
 * input feedback (touch directional burst, fire ripple, and subtle corner status
 * badge), swipe-to-move steering, and press/tap/multi-touch-to-fire input.
 */
class DiggerGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Choreographer.FrameCallback {

    private val density = resources.displayMetrics.density

    private val frameBitmap: Bitmap = Bitmap.createBitmap(
        DiggerNative.SCREEN_WIDTH,
        DiggerNative.SCREEN_HEIGHT,
        Bitmap.Config.ARGB_8888
    )

    private val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isDither = false
        isAntiAlias = false
    }

    private val swipeArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD54F")
        style = Paint.Style.FILL
    }

    private val swipeHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5B700")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val fireRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    private val fireCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8812141E")
        style = Paint.Style.FILL
    }

    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#55F5B700")
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5B700")
        textSize = 11f * density
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
        isFakeBoldText = true
    }

    private val fireDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val fireDotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAFF7043")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val srcRect = Rect(0, 0, DiggerNative.SCREEN_WIDTH, DiggerNative.SCREEN_HEIGHT)
    private val dstRect = Rect()
    private val arrowPath = Path()
    private val badgeRect = RectF()

    private var lastFrameSeq: Long = -1L
    private var running = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    var swipeController: SwipeController? = null
    var onPhasePolled: ((Int) -> Unit)? = null

    private var lastPolledPhase = -1
    private var fireReady = true

    // Instant visual feedback state (drawn at 60/120Hz directly on top)
    private var activeDir = DiggerNative.DIR_NONE
    private var swipeBurstDir = DiggerNative.DIR_NONE
    private var swipeBurstX = 0f
    private var swipeBurstY = 0f
    private var swipeBurstTimeMs = 0L

    private var firePulseX = 0f
    private var firePulseY = 0f
    private var firePulseTimeMs = 0L
    private var firePulseWasReady = true

    private val stationaryHoldRunnable = Runnable {
        swipeController?.onStationaryHold()
    }

    fun showSwipeFeedback(dirMask: Int, x: Float, y: Float) {
        activeDir = dirMask
        swipeBurstDir = dirMask
        swipeBurstX = x
        swipeBurstY = y
        swipeBurstTimeMs = SystemClock.uptimeMillis()
        performHapticFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
        invalidate()
    }

    fun updateActiveDirection(dirMask: Int) {
        if (activeDir != dirMask) {
            activeDir = dirMask
            invalidate()
        }
    }

    fun showFireFeedback(x: Float, y: Float, isReady: Boolean) {
        firePulseX = x
        firePulseY = y
        firePulseWasReady = isReady
        firePulseTimeMs = SystemClock.uptimeMillis()
        performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
        invalidate()
    }

    fun startRendering() {
        if (running) return
        running = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stopRendering() {
        running = false
        removeCallbacks(stationaryHoldRunnable)
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return

        var needsDraw = false
        val seq = DiggerNative.nativeCopyFrame(frameBitmap, lastFrameSeq)
        if (seq != lastFrameSeq) {
            lastFrameSeq = seq
            needsDraw = true
        }

        val phase = DiggerNative.nativeGetPhase()
        if (phase != lastPolledPhase) {
            lastPolledPhase = phase
            onPhasePolled?.invoke(phase)
            needsDraw = true
        }

        val ready = if (phase == DiggerNative.PHASE_PLAYING) DiggerNative.nativeIsFireReady() else true
        if (ready != fireReady) {
            fireReady = ready
            needsDraw = true
        }

        val now = SystemClock.uptimeMillis()
        if (now - swipeBurstTimeMs <= SWIPE_FEEDBACK_DURATION_MS ||
            now - firePulseTimeMs <= FIRE_FEEDBACK_DURATION_MS
        ) {
            needsDraw = true
        }

        if (needsDraw) {
            invalidate()
        }

        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeDstRect(w, h)
    }

    private fun computeDstRect(viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return
        val targetAspect = DiggerNative.SCREEN_WIDTH.toFloat() / DiggerNative.SCREEN_HEIGHT.toFloat()
        val viewAspect = viewW.toFloat() / viewH.toFloat()

        val drawW: Int
        val drawH: Int
        if (viewAspect > targetAspect) {
            drawH = viewH
            drawW = (viewH * targetAspect).toInt()
        } else {
            drawW = viewW
            drawH = (viewW / targetAspect).toInt()
        }
        val left = (viewW - drawW) / 2
        val top = (viewH - drawH) / 2
        dstRect.set(left, top, left + drawW, top + drawH)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        if (dstRect.width() > 0 && dstRect.height() > 0) {
            canvas.drawBitmap(frameBitmap, srcRect, dstRect, pixelPaint)
        }

        val now = SystemClock.uptimeMillis()
        drawSwipeBurst(canvas, now)
        drawFirePulse(canvas, now)
        if (lastPolledPhase == DiggerNative.PHASE_PLAYING) {
            drawInputStatusBadge(canvas, now)
        }
    }

    private fun drawSwipeBurst(canvas: Canvas, now: Long) {
        val elapsed = now - swipeBurstTimeMs
        if (swipeBurstDir == DiggerNative.DIR_NONE || elapsed < 0L || elapsed > SWIPE_FEEDBACK_DURATION_MS) {
            return
        }
        val progress = elapsed.toFloat() / SWIPE_FEEDBACK_DURATION_MS.toFloat()
        val alpha = ((1f - progress) * 235f).toInt().coerceIn(0, 255)
        val travel = progress * 22f * density
        val radius = (18f + progress * 16f) * density

        var cx = swipeBurstX
        var cy = swipeBurstY
        val rotDeg: Float
        when (swipeBurstDir) {
            DiggerNative.DIR_UP -> {
                cy -= travel
                rotDeg = 0f
            }
            DiggerNative.DIR_DOWN -> {
                cy += travel
                rotDeg = 180f
            }
            DiggerNative.DIR_LEFT -> {
                cx -= travel
                rotDeg = -90f
            }
            DiggerNative.DIR_RIGHT -> {
                cx += travel
                rotDeg = 90f
            }
            else -> return
        }

        swipeHaloPaint.alpha = (alpha * 0.6f).toInt()
        canvas.drawCircle(cx, cy, radius, swipeHaloPaint)

        swipeArrowPaint.alpha = alpha
        drawTriangleArrow(canvas, cx, cy, 13f * density, rotDeg, swipeArrowPaint)
    }

    private fun drawFirePulse(canvas: Canvas, now: Long) {
        val elapsed = now - firePulseTimeMs
        if (firePulseTimeMs == 0L || elapsed < 0L || elapsed > FIRE_FEEDBACK_DURATION_MS) {
            return
        }
        val progress = elapsed.toFloat() / FIRE_FEEDBACK_DURATION_MS.toFloat()
        val alpha = ((1f - progress) * 240f).toInt().coerceIn(0, 255)
        val outerR = (14f + progress * 34f) * density
        val innerR = (10f * (1f - progress * 0.5f)) * density

        val baseColor = if (firePulseWasReady) Color.parseColor("#FF5722") else Color.parseColor("#90A4AE")
        fireRingPaint.color = baseColor
        fireRingPaint.alpha = alpha
        canvas.drawCircle(firePulseX, firePulseY, outerR, fireRingPaint)

        fireCorePaint.color = if (firePulseWasReady) Color.parseColor("#FFD54F") else Color.parseColor("#CFD8DC")
        fireCorePaint.alpha = (alpha * 0.7f).toInt()
        canvas.drawCircle(firePulseX, firePulseY, innerR, fireCorePaint)
    }

    private fun drawInputStatusBadge(canvas: Canvas, now: Long) {
        val pad = 10f * density
        val badgeW = 68f * density
        val badgeH = 32f * density
        val left = pad
        val top = height - pad - badgeH
        if (top < 0f) return

        val recentSwipe = (now - swipeBurstTimeMs) in 0L..SWIPE_FEEDBACK_DURATION_MS
        val recentFire = (now - firePulseTimeMs) in 0L..FIRE_FEEDBACK_DURATION_MS

        badgeRect.set(left, top, left + badgeW, top + badgeH)
        canvas.drawRoundRect(badgeRect, 10f * density, 10f * density, badgeBgPaint)
        badgeStrokePaint.color = when {
            recentFire -> Color.parseColor("#EEFF5722")
            recentSwipe -> Color.parseColor("#EEF5B700")
            else -> Color.parseColor("#44FFFFFF")
        }
        canvas.drawRoundRect(badgeRect, 10f * density, 10f * density, badgeStrokePaint)

        // Left half of badge: active latched direction arrow
        val dirCx = left + badgeW * 0.32f
        val dirCy = top + badgeH * 0.5f
        if (activeDir != DiggerNative.DIR_NONE) {
            val rotDeg = when (activeDir) {
                DiggerNative.DIR_UP -> 0f
                DiggerNative.DIR_DOWN -> 180f
                DiggerNative.DIR_LEFT -> -90f
                DiggerNative.DIR_RIGHT -> 90f
                else -> 0f
            }
            swipeArrowPaint.alpha = if (recentSwipe) 255 else 175
            drawTriangleArrow(canvas, dirCx, dirCy, 7.5f * density, rotDeg, swipeArrowPaint)
        } else {
            badgeTextPaint.alpha = 120
            canvas.drawText("•", dirCx, dirCy + 4f * density, badgeTextPaint)
        }

        // Right half of badge: fireball ready indicator dot (pulses bright on press)
        val fireCx = left + badgeW * 0.72f
        val fireCy = dirCy
        val dotR = (if (recentFire) 7.5f else 5.5f) * density
        if (fireReady) {
            fireDotPaint.color = if (recentFire) Color.parseColor("#FFD54F") else Color.parseColor("#FF5722")
            fireDotPaint.alpha = if (recentFire) 255 else 210
            canvas.drawCircle(fireCx, fireCy, dotR, fireDotPaint)
        } else {
            fireDotStrokePaint.alpha = if (recentFire) 230 else 110
            canvas.drawCircle(fireCx, fireCy, dotR, fireDotStrokePaint)
        }
    }

    private fun drawTriangleArrow(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        rotationDeg: Float,
        paint: Paint
    ) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(rotationDeg)
        arrowPath.reset()
        arrowPath.moveTo(0f, -size)
        arrowPath.lineTo(size * 0.9f, size * 0.75f)
        arrowPath.lineTo(-size * 0.9f, size * 0.75f)
        arrowPath.close()
        canvas.drawPath(arrowPath, paint)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val controller = swipeController ?: return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                controller.onTouchDown(event.x, event.y)
                removeCallbacks(stationaryHoldRunnable)
                postDelayed(stationaryHoldRunnable, PRESS_FIRE_DELAY_MS)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Pressing anywhere with a second finger fires immediately while swiping!
                val ptrIndex = event.actionIndex
                controller.onSecondaryPointerDown(event.getX(ptrIndex), event.getY(ptrIndex))
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    val prevDir = controller.activeDirection
                    controller.onTouchMove(event.getX(idx), event.getY(idx))
                    if (controller.activeDirection != prevDir) {
                        removeCallbacks(stationaryHoldRunnable)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(stationaryHoldRunnable)
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    controller.onTouchUp(event.getX(idx), event.getY(idx))
                } else {
                    controller.onTouchCancel()
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val ptrIndex = event.actionIndex
                if (event.getPointerId(ptrIndex) == activePointerId) {
                    removeCallbacks(stationaryHoldRunnable)
                    controller.onTouchUp(event.getX(ptrIndex), event.getY(ptrIndex))
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(stationaryHoldRunnable)
                controller.onTouchCancel()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    companion object {
        private const val PRESS_FIRE_DELAY_MS = 85L
        private const val SWIPE_FEEDBACK_DURATION_MS = 220L
        private const val FIRE_FEEDBACK_DURATION_MS = 210L
    }
}
