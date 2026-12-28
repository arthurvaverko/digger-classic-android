package com.diggerclassic.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min

/**
 * Dedicated ergonomic swipe pad (with live directional glow feedback and an
 * optional D-Pad tap mode) so thumbs never obscure the classic 640x400 playfield.
 */
class SwipePadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var swipeController: SwipeController? = null

    var activeDirection: Int = DiggerNative.DIR_NONE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var dpadMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private val density = resources.displayMetrics.density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#11131E")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A2F48")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val activeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33F5B700")
        style = Paint.Style.FILL
    }
    private val arrowIdlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#545C7A")
        style = Paint.Style.FILL
    }
    private val arrowActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5B700")
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6E7694")
        textSize = 11f * density
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val padRect = RectF()
    private val arrowPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val inset = 2f * density
        padRect.set(inset, inset, w - inset, h - inset)
        val corner = 16f * density
        canvas.drawRoundRect(padRect, corner, corner, bgPaint)
        canvas.drawRoundRect(padRect, corner, corner, borderPaint)

        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) * 0.32f
        val arrowSize = min(w, h) * 0.11f

        // Center subtle label
        val centerText = when (activeDirection) {
            DiggerNative.DIR_UP -> "UP"
            DiggerNative.DIR_DOWN -> "DOWN"
            DiggerNative.DIR_LEFT -> "LEFT"
            DiggerNative.DIR_RIGHT -> "RIGHT"
            else -> if (dpadMode) "D-PAD" else "SWIPE"
        }
        canvas.drawText(centerText, cx, cy + labelPaint.textSize * 0.35f, labelPaint)

        // Draw four cardinal arrows
        drawArrow(canvas, cx, cy - radius, arrowSize, 0f, activeDirection == DiggerNative.DIR_UP)
        drawArrow(canvas, cx, cy + radius, arrowSize, 180f, activeDirection == DiggerNative.DIR_DOWN)
        drawArrow(canvas, cx - radius, cy, arrowSize, -90f, activeDirection == DiggerNative.DIR_LEFT)
        drawArrow(canvas, cx + radius, cy, arrowSize, 90f, activeDirection == DiggerNative.DIR_RIGHT)
    }

    private fun drawArrow(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        rotationDeg: Float,
        active: Boolean
    ) {
        if (active) {
            canvas.drawCircle(x, y, size * 1.45f, activeRingPaint)
        }
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(rotationDeg)
        arrowPath.reset()
        arrowPath.moveTo(0f, -size)
        arrowPath.lineTo(size * 0.95f, size * 0.75f)
        arrowPath.lineTo(-size * 0.95f, size * 0.75f)
        arrowPath.close()
        canvas.drawPath(arrowPath, if (active) arrowActivePaint else arrowIdlePaint)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val controller = swipeController ?: return super.onTouchEvent(event)

        if (dpadMode) {
            return handleDpadTouch(event, controller)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                controller.onTouchDown(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    controller.onTouchMove(event.getX(idx), event.getY(idx))
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    controller.onTouchUp(event.getX(idx), event.getY(idx))
                } else {
                    controller.onTouchCancel()
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                controller.onTouchCancel()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleDpadTouch(event: MotionEvent, controller: SwipeController): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val dx = event.x - width / 2f
                val dy = event.y - height / 2f
                val deadzone = min(width, height) * 0.10f
                val dir = if (abs(dx) < deadzone && abs(dy) < deadzone) {
                    DiggerNative.DIR_NONE
                } else if (abs(dx) >= abs(dy)) {
                    if (dx > 0f) DiggerNative.DIR_RIGHT else DiggerNative.DIR_LEFT
                } else {
                    if (dy > 0f) DiggerNative.DIR_DOWN else DiggerNative.DIR_UP
                }
                controller.forceDirection(dir)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (controller.mode == SwipeController.Mode.HOLD_DRAG) {
                    controller.stopMovement()
                }
                return true
            }
        }
        return true
    }
}
