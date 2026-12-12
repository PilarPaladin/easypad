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
    resetNonce: Int = 0,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context -> GamepadView(context) },
        update = { view ->
            view.transport = transport
            if (view.gamepadLayout != layout) {
                view.setGamepadLayout(layout)
            }
            if (view.lastResetNonce != resetNonce) {
                view.lastResetNonce = resetNonce
                view.resetInputState()
            }
        }
    )
}

private class GamepadView(context: Context) : View(context) {
    var transport: GamepadTransport? = null
    var gamepadLayout: GamepadLayout? = null
        private set
    var lastResetNonce: Int = 0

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

    fun setGamepadLayout(newLayout: GamepadLayout) {
        val hadPrevious = gamepadLayout != null
        gamepadLayout = newLayout
        currentState = router.reset()
        if (hadPrevious) {
            transport?.flushNeutral()
        }
        resolveControls()
        invalidate()
    }

    fun resetInputState() {
        currentState = router.reset()
        invalidate()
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
            val density = resources.displayMetrics.density
            // Respect Android's 200dp per-edge cap, centered vertically over the primary bezel controls
            val maxStripHeight = (200f * density).toInt().coerceAtMost(h)
            val top = ((h - maxStripHeight) / 2).coerceAtLeast(0)
            val bottom = (top + maxStripHeight).coerceAtMost(h)
            val stripW = (w * 0.04f).toInt().coerceAtLeast((24f * density).toInt())
            exclusionRects[0].set(0, top, stripW, bottom)
            exclusionRects[1].set(w - stripW, top, w, bottom)
            systemGestureExclusionRects = exclusionRects
        }
    }

    private fun resolveControls() {
        val l = gamepadLayout ?: return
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
        router.setControls(resolvedControls)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val idx = event.actionIndex
        var changed = false

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val id = event.getPointerId(idx)
                changed = router.onPointerDown(id, event.getX(idx), event.getY(idx), resolvedControls)
                if (changed) currentState = router.currentState
            }
            MotionEvent.ACTION_MOVE -> {
                var anyBoundMoved = false
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    if (router.updatePointerPosition(id, event.getX(i), event.getY(i))) {
                        anyBoundMoved = true
                    }
                }
                if (anyBoundMoved) {
                    changed = router.commitPointerMoves()
                    if (changed) currentState = router.currentState
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(idx)
                changed = router.onPointerUp(id)
                if (changed) currentState = router.currentState
            }
            MotionEvent.ACTION_CANCEL -> {
                currentState = router.reset()
                changed = true
            }
        }

        if (changed) {
            // Transport-before-UI ordering
            transport?.submitState(currentState, event.eventTime, router.lastChangeWasDigitalEdge)
            invalidate()
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        for (i in resolvedControls.indices) {
            val rc = resolvedControls[i]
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

        // Resting cross silhouette
        canvas.drawRoundRect(rc.cx - r, rc.cy - arm, rc.cx + r, rc.cy + arm, 12f, 12f, fillRestPaint)
        canvas.drawRoundRect(rc.cx - arm, rc.cy - r, rc.cx + arm, rc.cy + r, 12f, 12f, fillRestPaint)

        // Highlight exact directional arm(s) matching the HatDirection sent on the wire
        val northActive = hat == HatDirection.NORTH || hat == HatDirection.NORTH_EAST || hat == HatDirection.NORTH_WEST
        val southActive = hat == HatDirection.SOUTH || hat == HatDirection.SOUTH_EAST || hat == HatDirection.SOUTH_WEST
        val eastActive = hat == HatDirection.EAST || hat == HatDirection.NORTH_EAST || hat == HatDirection.SOUTH_EAST
        val westActive = hat == HatDirection.WEST || hat == HatDirection.NORTH_WEST || hat == HatDirection.SOUTH_WEST

        if (northActive) {
            canvas.drawRoundRect(rc.cx - arm, rc.cy - r, rc.cx + arm, rc.cy, 12f, 12f, fillPressedPaint)
        }
        if (southActive) {
            canvas.drawRoundRect(rc.cx - arm, rc.cy, rc.cx + arm, rc.cy + r, 12f, 12f, fillPressedPaint)
        }
        if (westActive) {
            canvas.drawRoundRect(rc.cx - r, rc.cy - arm, rc.cx, rc.cy + arm, 12f, 12f, fillPressedPaint)
        }
        if (eastActive) {
            canvas.drawRoundRect(rc.cx, rc.cy - arm, rc.cx + r, rc.cy + arm, 12f, 12f, fillPressedPaint)
        }

        // Subtle central deadzone ring (matches 20% deadzone in ClusterResolver)
        canvas.drawCircle(rc.cx, rc.cy, r * 0.20f, strokePaint)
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
            drawFittedLabel(canvas, el.label, rc.cx, rc.cy, minOf(rc.width, rc.height) * 0.38f, rc.width * 0.80f)
        } else {
            val r = minOf(rc.width, rc.height) * 0.5f
            canvas.drawCircle(rc.cx, rc.cy, r, fill)
            canvas.drawCircle(rc.cx, rc.cy, r, strokePaint)
            drawFittedLabel(canvas, el.label, rc.cx, rc.cy, r * 0.72f, r * 1.65f)
        }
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
        drawFittedLabel(canvas, el.label, rc.cx, rc.cy, minOf(rc.width, rc.height) * 0.38f, rc.width * 0.80f)
    }

    private fun drawCluster(canvas: Canvas, rc: ResolvedControl, el: ControlElement.Cluster) {
        val minDim = minOf(rc.width, rc.height)
        for (i in el.members.indices) {
            val m = el.members[i]
            val mx = rc.cx + m.relX * rc.width
            val my = rc.cy + m.relY * rc.height
            val mr = m.relRadius * minDim
            val pressed = currentState.isPressed(m.button)
            canvas.drawCircle(mx, my, mr, if (pressed) fillPressedPaint else fillRestPaint)
            canvas.drawCircle(mx, my, mr, strokePaint)
            drawFittedLabel(canvas, m.label, mx, my, mr * 0.72f, mr * 1.65f)
        }
    }

    private fun drawFittedLabel(
        canvas: Canvas,
        label: String,
        cx: Float,
        cy: Float,
        desiredSize: Float,
        maxWidth: Float
    ) {
        textPaint.textSize = desiredSize
        val measured = textPaint.measureText(label)
        if (measured > maxWidth && measured > 0f) {
            textPaint.textSize = desiredSize * (maxWidth / measured)
        }
        canvas.drawText(label, cx, cy + textPaint.textSize * 0.35f, textPaint)
    }
}
