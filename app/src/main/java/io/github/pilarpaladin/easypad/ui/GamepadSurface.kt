package io.github.pilarpaladin.easypad.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.github.pilarpaladin.easypad.input.ResolvedControl
import io.github.pilarpaladin.easypad.input.TouchRouter
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.transport.GamepadTransport

@Composable
fun GamepadSurface(
    layout: GamepadLayout,
    transport: GamepadTransport?,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            GamepadView(context).apply {
                this.transport = transport
                this.layout = layout
            }
        },
        update = { view ->
            view.transport = transport
            if (view.layout != layout) {
                view.layout = layout
            }
        }
    )
}

private class GamepadView(context: Context) : View(context) {
    var transport: GamepadTransport? = null
    var layout: GamepadLayout? = null
        set(value) {
            field = value
            resolveControls()
            invalidate()
        }

    private val router = TouchRouter()
    private var resolvedControls: List<ResolvedControl> = emptyList()
    private var currentState: GamepadState = GamepadState.NEUTRAL

    // Pre-allocated paints for zero-allocation 120 Hz rendering
    private val bgPaint = Paint().apply { color = Color.rgb(18, 18, 22) }
    private val fillRestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(42, 44, 52)
        style = Paint.Style.FILL
    }
    private val fillPressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(66, 133, 244)
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(120, 125, 140)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(90, 95, 110)
        style = Paint.Style.STROKE
        strokeWidth = 8f
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val exclusionRects = listOf(Rect(), Rect())

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resolveControls()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val stripW = (w * 0.04f).toInt().coerceAtLeast(24)
            exclusionRects[0].set(0, 0, stripW, h)
            exclusionRects[1].set(w - stripW, 0, w, h)
            systemGestureExclusionRects = exclusionRects
        }
    }

    private fun resolveControls() {
        val l = layout ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // Aspect-capped layout unit (16:9 reference)
        val unit = minOf(h, w * 9f / 16f)
        resolvedControls = l.controls.map { el ->
            ResolvedControl(
                element = el,
                cx = el.cx * w,
                cy = el.cy * h,
                width = el.width * unit,
                height = el.height * unit
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val idx = event.actionIndex
        var changed = false
        var urgent = false

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val id = event.getPointerId(idx)
                val (next, edge) = router.onPointerDown(id, event.getX(idx), event.getY(idx), resolvedControls)
                currentState = next
                urgent = edge
                changed = true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val (next, edge) = router.onPointerMove(id, event.getX(i), event.getY(i))
                    currentState = next
                    if (edge) urgent = true
                    changed = true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(idx)
                val (next, edge) = router.onPointerUp(id)
                currentState = next
                urgent = edge
                changed = true
            }
            MotionEvent.ACTION_CANCEL -> {
                currentState = router.reset()
                urgent = true
                changed = true
            }
        }

        if (changed) {
            // Transport-before-UI ordering
            transport?.submitState(currentState, event.eventTime, urgent)
            invalidate()
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        for (rc in resolvedControls) {
            when (val el = rc.element) {
                is ControlElement.Stick -> drawStick(canvas, rc, el)
                is ControlElement.Dpad -> drawDpad(canvas, rc)
                is ControlElement.Button -> drawButton(canvas, rc, el)
                is ControlElement.Trigger -> drawTrigger(canvas, rc, el)
                is ControlElement.Cluster -> drawCluster(canvas, rc, el)
            }
        }
    }

    private fun drawStick(canvas: Canvas, rc: ResolvedControl, el: ControlElement.Stick) {
        val r = minOf(rc.width, rc.height) * 0.5f
        canvas.drawCircle(rc.cx, rc.cy, r, fillRestPaint)
        canvas.drawCircle(rc.cx, rc.cy, r, strokePaint)
        val ax = if (el.side == StickSide.LEFT) currentState.leftStickX else currentState.rightStickX
        val ay = if (el.side == StickSide.LEFT) currentState.leftStickY else currentState.rightStickY
        val capX = rc.cx + ax * r * 0.65f
        val capY = rc.cy + ay * r * 0.65f
        if (ax != 0f || ay != 0f) {
            canvas.drawLine(rc.cx, rc.cy, capX, capY, shaftPaint)
        }
        val capPaint = if (ax != 0f || ay != 0f) fillPressedPaint else strokePaint
        canvas.drawCircle(capX, capY, r * 0.42f, capPaint)
    }

    private fun drawDpad(canvas: Canvas, rc: ResolvedControl) {
        val r = minOf(rc.width, rc.height) * 0.5f
        val arm = r * 0.36f
        val hat = currentState.hatDirection
        canvas.drawRoundRect(rc.cx - r, rc.cy - arm, rc.cx + r, rc.cy + arm, 12f, 12f, fillRestPaint)
        canvas.drawRoundRect(rc.cx - arm, rc.cy - r, rc.cx + arm, rc.cy + r, 12f, 12f, fillRestPaint)
        canvas.drawCircle(rc.cx, rc.cy, r * 0.20f, strokePaint)
        if (hat != HatDirection.CENTER) {
            val hx = when (hat) {
                HatDirection.NORTH_EAST, HatDirection.EAST, HatDirection.SOUTH_EAST -> rc.cx + r * 0.62f
                HatDirection.NORTH_WEST, HatDirection.WEST, HatDirection.SOUTH_WEST -> rc.cx - r * 0.62f
                else -> rc.cx
            }
            val hy = when (hat) {
                HatDirection.NORTH_WEST, HatDirection.NORTH, HatDirection.NORTH_EAST -> rc.cy - r * 0.62f
                HatDirection.SOUTH_WEST, HatDirection.SOUTH, HatDirection.SOUTH_EAST -> rc.cy + r * 0.62f
                else -> rc.cy
            }
            canvas.drawCircle(hx, hy, arm * 0.65f, fillPressedPaint)
        }
    }

    private fun drawButton(canvas: Canvas, rc: ResolvedControl, el: ControlElement.Button) {
        val pressed = currentState.isPressed(el.button)
        val fill = if (pressed) fillPressedPaint else fillRestPaint
        if (rc.width > rc.height * 1.25f) {
            canvas.drawRoundRect(
                rc.cx - rc.width * 0.5f,
                rc.cy - rc.height * 0.5f,
                rc.cx + rc.width * 0.5f,
                rc.cy + rc.height * 0.5f,
                rc.height * 0.35f,
                rc.height * 0.35f,
                fill
            )
            canvas.drawRoundRect(
                rc.cx - rc.width * 0.5f,
                rc.cy - rc.height * 0.5f,
                rc.cx + rc.width * 0.5f,
                rc.cy + rc.height * 0.5f,
                rc.height * 0.35f,
                rc.height * 0.35f,
                strokePaint
            )
        } else {
            val r = minOf(rc.width, rc.height) * 0.5f
            canvas.drawCircle(rc.cx, rc.cy, r, fill)
            canvas.drawCircle(rc.cx, rc.cy, r, strokePaint)
        }
        textPaint.textSize = minOf(rc.width, rc.height) * 0.38f
        canvas.drawText(el.label, rc.cx, rc.cy + textPaint.textSize * 0.35f, textPaint)
    }

    private fun drawTrigger(canvas: Canvas, rc: ResolvedControl, el: ControlElement.Trigger) {
        val valNorm = if (el.side == TriggerSide.LEFT) currentState.leftTrigger else currentState.rightTrigger
        val fill = if (valNorm > 0f) fillPressedPaint else fillRestPaint
        canvas.drawRoundRect(
            rc.cx - rc.width * 0.5f,
            rc.cy - rc.height * 0.5f,
            rc.cx + rc.width * 0.5f,
            rc.cy + rc.height * 0.5f,
            rc.height * 0.35f,
            rc.height * 0.35f,
            fill
        )
        canvas.drawRoundRect(
            rc.cx - rc.width * 0.5f,
            rc.cy - rc.height * 0.5f,
            rc.cx + rc.width * 0.5f,
            rc.cy + rc.height * 0.5f,
            rc.height * 0.35f,
            rc.height * 0.35f,
            strokePaint
        )
        textPaint.textSize = minOf(rc.width, rc.height) * 0.38f
        canvas.drawText(el.label, rc.cx, rc.cy + textPaint.textSize * 0.35f, textPaint)
    }

    private fun drawCluster(canvas: Canvas, rc: ResolvedControl, el: ControlElement.Cluster) {
        val minDim = minOf(rc.width, rc.height)
        for (m in el.members) {
            val mx = rc.cx + m.relX * rc.width
            val my = rc.cy + m.relY * rc.height
            val mr = m.relRadius * minDim
            val pressed = currentState.isPressed(m.button)
            canvas.drawCircle(mx, my, mr, if (pressed) fillPressedPaint else fillRestPaint)
            canvas.drawCircle(mx, my, mr, strokePaint)
            textPaint.textSize = mr * 0.72f
            canvas.drawText(m.label, mx, my + textPaint.textSize * 0.35f, textPaint)
        }
    }
}
