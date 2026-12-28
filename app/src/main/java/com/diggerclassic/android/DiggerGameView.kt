package com.diggerclassic.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View

/**
 * Fullscreen landscape renderer for the authentic 640x400 Digger Remastered
 * framebuffer with crisp nearest-neighbor scaling, swipe-to-move steering,
 * and press/tap/multi-touch-to-fire input.
 */
class DiggerGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Choreographer.FrameCallback {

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

    private val srcRect = Rect(0, 0, DiggerNative.SCREEN_WIDTH, DiggerNative.SCREEN_HEIGHT)
    private val dstRect = Rect()

    private var lastFrameSeq: Long = -1L
    private var running = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    var swipeController: SwipeController? = null
    var onPhasePolled: ((Int) -> Unit)? = null

    private var lastPolledPhase = -1

    private val stationaryHoldRunnable = Runnable {
        swipeController?.onStationaryHold()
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

        val seq = DiggerNative.nativeCopyFrame(frameBitmap, lastFrameSeq)
        if (seq != lastFrameSeq) {
            lastFrameSeq = seq
            invalidate()
        }

        val phase = DiggerNative.nativeGetPhase()
        if (phase != lastPolledPhase) {
            lastPolledPhase = phase
            onPhasePolled?.invoke(phase)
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
                controller.onSecondaryPointerDown()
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
        private const val PRESS_FIRE_DELAY_MS = 140L
    }
}
