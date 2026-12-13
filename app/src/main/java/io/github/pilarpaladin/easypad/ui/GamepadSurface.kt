package io.github.pilarpaladin.easypad.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.withSave
import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.haptics.LocalHapticsEngine
import io.github.pilarpaladin.easypad.input.DynamicStickVisualState
import io.github.pilarpaladin.easypad.input.GamepadInputBlender
import io.github.pilarpaladin.easypad.input.HardwareInputBridge
import io.github.pilarpaladin.easypad.input.HardwareMaskReceiver
import io.github.pilarpaladin.easypad.input.MotionInputBridge
import io.github.pilarpaladin.easypad.input.MotionStateReceiver
import io.github.pilarpaladin.easypad.input.ProgressiveTriggerVisualState
import io.github.pilarpaladin.easypad.input.ResolvedControl
import io.github.pilarpaladin.easypad.input.SurfaceResetBridge
import io.github.pilarpaladin.easypad.input.SurfaceResetReceiver
import io.github.pilarpaladin.easypad.input.TouchRouter
import io.github.pilarpaladin.easypad.input.VolumeKeyMapper
import io.github.pilarpaladin.easypad.model.ClusterMemberKind
import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.DpadArm
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.transport.GamepadTransport

@Composable
fun GamepadSurface(
    layout: GamepadLayout,
    transport: GamepadTransport?,
    haptics: LocalHapticsEngine?,
    gyroConfig: GyroConfig,
    modifier: Modifier = Modifier,
    tiltSteeringConfig: TiltSteeringConfig = TiltSteeringConfig(),
    stickCurveConfig: StickCurveConfig = StickCurveConfig(),
    triggerProfileConfig: TriggerProfileConfig = TriggerProfileConfig(),
    overlayOpacity: Float = GamepadProfile.MAX_OVERLAY_OPACITY,
    motionInputBridge: MotionInputBridge? = null,
    hardwareInputBridge: HardwareInputBridge? = null,
    surfaceResetBridge: SurfaceResetBridge? = null,
    resetNonce: Int = 0,
    interactive: Boolean = true
) {
    AndroidView(
        modifier = modifier,
        factory = { context -> GamepadView(context) },
        update = { view ->
            view.transport = transport
            view.haptics = haptics
            view.interactive = interactive
            view.bindMotionInputBridge(motionInputBridge)
            view.bindHardwareInputBridge(hardwareInputBridge)
            view.bindSurfaceResetBridge(surfaceResetBridge)
            view.updateInputTuning(stickCurveConfig, triggerProfileConfig)
            view.updateDisplayOpacity(overlayOpacity)
            view.updateMotionConfig(gyroConfig, tiltSteeringConfig)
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

private class GamepadView(context: Context) : View(context), HardwareMaskReceiver, MotionStateReceiver, SurfaceResetReceiver {
    var transport: GamepadTransport? = null
    var haptics: LocalHapticsEngine? = null
    var interactive: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (!value) {
                removeCallbacks(routerTickRunnable)
            }
            // Restoring 100% opacity when an overlay opens (or dimming back on close) needs immediate redraw
            invalidate()
        }
    var gamepadLayout: GamepadLayout? = null
        private set
    var lastResetNonce: Int = 0

    // Pre-allocated timer runnable for Turbo rapid-fire & Touchpad short pulses (zero allocations)
    private val routerTickRunnable = Runnable { handleRouterTick() }

    private val router = TouchRouter()
    private val glyphDrawer = VectorGlyphDrawer()
    private val artCache = ArtAssetCache(context.applicationContext)
    private var resolvedControls: List<ResolvedControl> = emptyList()
    private var touchState: GamepadState = GamepadState.NEUTRAL
    private var effectiveState: GamepadState = GamepadState.NEUTRAL
    private var gyroConfig: GyroConfig = GyroConfig()
    private var gyroDx: Float = 0f
    private var gyroDy: Float = 0f
    private var tiltConfig: TiltSteeringConfig = TiltSteeringConfig()
    private var tiltSteerX: Float = 0f
    private var stickCurveConfig: StickCurveConfig = StickCurveConfig()
    private var triggerProfileConfig: TriggerProfileConfig = TriggerProfileConfig()
    private var profileOverlayOpacity: Float = GamepadProfile.MAX_OVERLAY_OPACITY
    private var motionInputBridge: MotionInputBridge? = null
    private var hardwareInputBridge: HardwareInputBridge? = null
    private var surfaceResetBridge: SurfaceResetBridge? = null
    private var hardwareInputMask: Int = 0

    // Pre-allocated paints & scratch rects for zero-allocation 120 Hz rendering
    private val bgPaint = Paint().apply { color = Color.rgb(18, 18, 22) }
    private val fillRestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val dynamicZonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val stickSocketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 8, 10, 14)
        style = Paint.Style.FILL
    }
    private val stickStemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 16, 20, 28)
        style = Paint.Style.FILL
    }
    private val stickShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val stickCapRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(55, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val dpadPressedPath = Path()
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 24, 26, 34)
        style = Paint.Style.FILL
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pressedBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconicStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    // Pre-allocated per-face-slot pressed paints (SOUTH=0, EAST=1, NORTH=2, WEST=3) for zero-alloc 120 Hz draws
    private val faceSlotHasColor = BooleanArray(4)
    private val faceIdleAccents = IntArray(4)
    private val facePressedGlyphColors = IntArray(4)
    private val facePressedFillPaints = Array(4) { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    private val facePressedStrokePaints = Array(4) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.8f
        }
    }
    private val facePressedBitmapPaints = Array(4) { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    // Pre-allocated per-trigger-side pressed paints (LEFT=0, RIGHT=1) for dual-tone triggers (e.g. Switch 2 cyan ZL / red ZR)
    private val triggerSlotHasColor = BooleanArray(2)
    private val triggerPressedGlyphColors = IntArray(2)
    private val triggerPressedFillPaints = Array(2) { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    private val triggerPressedStrokePaints = Array(2) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
    }
    private val triggerPressedBitmapPaints = Array(2) { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    private val scratchRect = RectF()
    private val exclusionRects = listOf(Rect(), Rect())
    private val touchpadDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(60, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val touchpadFlashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 138, 180, 248)
        style = Paint.Style.FILL
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 138, 180, 248)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private var restLabelColor: Int = Color.WHITE
    private var pressedLabelColor: Int = Color.WHITE

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        isSoundEffectsEnabled = false
    }

    fun setGamepadLayout(newLayout: GamepadLayout) {
        val hadPrevious = gamepadLayout != null
        removeCallbacks(routerTickRunnable)
        gamepadLayout = newLayout
        applyThemePaints(newLayout)
        touchState = router.reset()
        effectiveState = GamepadState.NEUTRAL
        if (hadPrevious && interactive) {
            transport?.flushNeutral()
        }
        resolveControls()
        invalidate()
    }

    fun bindMotionInputBridge(bridge: MotionInputBridge?) {
        if (motionInputBridge === bridge) return
        if (motionInputBridge?.receiver === this) {
            motionInputBridge?.receiver = null
        }
        motionInputBridge = bridge
        bridge?.receiver = this
        val syncedDx = bridge?.gyroDx ?: 0f
        val syncedDy = bridge?.gyroDy ?: 0f
        val syncedTilt = bridge?.tiltSteerX ?: 0f
        if (gyroDx != syncedDx || gyroDy != syncedDy || tiltSteerX != syncedTilt) {
            gyroDx = syncedDx
            gyroDy = syncedDy
            tiltSteerX = syncedTilt
            invalidate()
        }
    }

    fun bindHardwareInputBridge(bridge: HardwareInputBridge?) {
        if (hardwareInputBridge === bridge) return
        if (hardwareInputBridge?.receiver === this) {
            hardwareInputBridge?.receiver = null
        }
        hardwareInputBridge = bridge
        bridge?.receiver = this
        val syncedMask = bridge?.currentMask ?: 0
        if (hardwareInputMask != syncedMask) {
            hardwareInputMask = syncedMask
            invalidate()
        }
    }

    fun bindSurfaceResetBridge(bridge: SurfaceResetBridge?) {
        if (surfaceResetBridge === bridge) return
        if (surfaceResetBridge?.receiver === this) {
            surfaceResetBridge?.receiver = null
        }
        surfaceResetBridge = bridge
        bridge?.receiver = this
    }

    override fun onSynchronousResetRequested() {
        resetInputState()
    }

    override fun onMotionValuesChanged(gyroDx: Float, gyroDy: Float, tiltSteerX: Float) {
        if (this.gyroDx == gyroDx && this.gyroDy == gyroDy && this.tiltSteerX == tiltSteerX) return
        this.gyroDx = gyroDx
        this.gyroDy = gyroDy
        this.tiltSteerX = tiltSteerX
        if (interactive) {
            val blended = applyMotionAndHardwareToState(touchState)
            if (blended != effectiveState) {
                effectiveState = blended
                // Transport-before-UI ordering
                transport?.submitState(effectiveState, 0L, false)
                invalidate()
            }
        }
    }

    override fun onHardwareMaskChanged(mask: Int, eventTimeMs: Long, isPressEdge: Boolean) {
        if (hardwareInputMask == mask) return
        hardwareInputMask = mask
        if (interactive) {
            val blended = applyMotionAndHardwareToState(touchState)
            if (blended != effectiveState) {
                effectiveState = blended
                // Transport-before-UI ordering with ~1 ms urgent digital bypass
                transport?.submitState(effectiveState, eventTimeMs, true)
            }
            if (isPressEdge) {
                haptics?.playDigitalPress()
            }
            invalidate()
        }
    }

    fun updateDisplayOpacity(newOpacity: Float) {
        val clamped = newOpacity.coerceIn(GamepadProfile.MIN_OVERLAY_OPACITY, GamepadProfile.MAX_OVERLAY_OPACITY)
        if (profileOverlayOpacity != clamped) {
            profileOverlayOpacity = clamped
            invalidate()
        }
    }

    fun updateInputTuning(
        newStickCurveConfig: StickCurveConfig,
        newTriggerProfileConfig: TriggerProfileConfig
    ) {
        if (stickCurveConfig != newStickCurveConfig) {
            stickCurveConfig = newStickCurveConfig
            router.stickCurveConfig = newStickCurveConfig
        }
        if (triggerProfileConfig != newTriggerProfileConfig) {
            triggerProfileConfig = newTriggerProfileConfig
            router.triggerProfileConfig = newTriggerProfileConfig
        }
    }

    fun updateMotionConfig(
        newGyroConfig: GyroConfig,
        newTiltConfig: TiltSteeringConfig
    ) {
        val changed = gyroConfig != newGyroConfig || tiltConfig != newTiltConfig
        gyroConfig = newGyroConfig
        tiltConfig = newTiltConfig
        if (changed && interactive) {
            val blended = applyMotionAndHardwareToState(touchState)
            if (blended != effectiveState) {
                effectiveState = blended
                transport?.submitState(effectiveState, 0L, false)
                invalidate()
            }
        }
    }

    private fun applyMotionAndHardwareToState(baseState: GamepadState): GamepadState =
        GamepadInputBlender.blend(
            touchState = baseState,
            gyroDx = gyroDx,
            gyroDy = gyroDy,
            gyroConfig = gyroConfig,
            tiltSteerX = tiltSteerX,
            tiltConfig = tiltConfig,
            hardwareInputMask = hardwareInputMask
        )

    fun resetInputState() {
        removeCallbacks(routerTickRunnable)
        touchState = router.reset()
        gyroDx = 0f
        gyroDy = 0f
        tiltSteerX = 0f
        hardwareInputMask = 0
        effectiveState = GamepadState.NEUTRAL
        invalidate()
    }

    private fun syncRouterTickSchedule(nowUptimeMs: Long) {
        removeCallbacks(routerTickRunnable)
        if (!interactive) return
        val nextAt = router.nextScheduledTickAtMs
        if (nextAt != Long.MAX_VALUE) {
            val delayMs = (nextAt - nowUptimeMs).coerceAtLeast(1L)
            postDelayed(routerTickRunnable, delayMs)
        }
    }

    private fun handleRouterTick() {
        if (!interactive) return
        val nowMs = SystemClock.uptimeMillis()
        val changed = router.advanceTime(nowMs)
        if (changed) {
            touchState = router.currentState
            if (router.lastHidStateChanged) {
                effectiveState = applyMotionAndHardwareToState(touchState)
                transport?.submitState(effectiveState, nowMs, router.lastChangeWasDigitalEdge)
            }
            if (router.lastTriggeredDigitalHaptic) {
                haptics?.playDigitalPress()
            }
            invalidate()
        }
        syncRouterTickSchedule(nowMs)
    }

    private fun applyThemePaints(layout: GamepadLayout) {
        val theme = layout.theme
        fillRestPaint.color = theme.restFillArgb
        fillPressedPaint.color = theme.pressedFillArgb
        strokePaint.color = theme.strokeArgb
        dynamicZonePaint.color = Color.argb(
            110,
            Color.red(theme.strokeArgb),
            Color.green(theme.strokeArgb),
            Color.blue(theme.strokeArgb)
        )
        restLabelColor = VectorGlyphDrawer.contrastColorFor(theme.restFillArgb)
        pressedLabelColor = VectorGlyphDrawer.contrastColorFor(theme.pressedFillArgb)
        val pressedTint = Color.argb(
            105,
            Color.red(theme.pressedFillArgb),
            Color.green(theme.pressedFillArgb),
            Color.blue(theme.pressedFillArgb)
        )
        pressedBitmapPaint.colorFilter = PorterDuffColorFilter(pressedTint, PorterDuff.Mode.SRC_ATOP)

        // Pre-populate per-face-button classic pressed colour paints once per layout change (zero allocations in onDraw)
        val pack = layout.effectiveArtPack()
        val faceButtons = arrayOf(GamepadButton.SOUTH, GamepadButton.EAST, GamepadButton.NORTH, GamepadButton.WEST)
        for (slot in 0..3) {
            val spec = FaceButtonColors.resolveOrNull(pack, faceButtons[slot], layout.useIconicFaceColors)
            if (spec != null) {
                faceSlotHasColor[slot] = true
                faceIdleAccents[slot] = spec.idleAccentArgb
                facePressedGlyphColors[slot] = spec.pressedGlyphArgb
                facePressedFillPaints[slot].color = spec.pressedFillArgb
                facePressedStrokePaints[slot].color = spec.pressedStrokeArgb
                facePressedBitmapPaints[slot].colorFilter =
                    PorterDuffColorFilter(spec.pressedBitmapTintArgb, PorterDuff.Mode.SRC_ATOP)
            } else {
                faceSlotHasColor[slot] = false
                facePressedBitmapPaints[slot].colorFilter = pressedBitmapPaint.colorFilter
            }
        }

        // Pre-populate per-side trigger pressed paints once per layout change (e.g. Switch 2 cyan ZL / coral-red ZR)
        val triggerSides = arrayOf(TriggerSide.LEFT, TriggerSide.RIGHT)
        for (slot in 0..1) {
            val spec = FaceButtonColors.resolveTriggerOrNull(pack, triggerSides[slot])
            if (spec != null) {
                triggerSlotHasColor[slot] = true
                triggerPressedGlyphColors[slot] = spec.pressedGlyphArgb
                triggerPressedFillPaints[slot].color = spec.pressedFillArgb
                triggerPressedStrokePaints[slot].color = spec.pressedStrokeArgb
                triggerPressedBitmapPaints[slot].colorFilter =
                    PorterDuffColorFilter(spec.pressedBitmapTintArgb, PorterDuff.Mode.SRC_ATOP)
            } else {
                triggerSlotHasColor[slot] = false
                triggerPressedBitmapPaints[slot].colorFilter = pressedBitmapPaint.colorFilter
            }
        }
    }

    private fun triggerSlotIndex(side: TriggerSide): Int = if (side == TriggerSide.LEFT) 0 else 1

    private fun pressedTriggerBitmapPaintFor(side: TriggerSide): Paint {
        val slot = triggerSlotIndex(side)
        return if (triggerSlotHasColor[slot]) triggerPressedBitmapPaints[slot] else pressedBitmapPaint
    }

    private fun pressedTriggerFillPaintFor(side: TriggerSide): Paint {
        val slot = triggerSlotIndex(side)
        return if (triggerSlotHasColor[slot]) triggerPressedFillPaints[slot] else fillPressedPaint
    }

    private fun pressedTriggerStrokePaintFor(side: TriggerSide, pressed: Boolean): Paint {
        val slot = triggerSlotIndex(side)
        return if (pressed && triggerSlotHasColor[slot]) triggerPressedStrokePaints[slot] else strokePaint
    }

    private fun pressedTriggerLabelColorFor(side: TriggerSide): Int {
        val slot = triggerSlotIndex(side)
        return if (triggerSlotHasColor[slot]) triggerPressedGlyphColors[slot] else pressedLabelColor
    }

    private fun pressedBitmapPaintFor(button: GamepadButton): Paint {
        val slot = FaceButtonColors.faceSlotIndex(button)
        if (slot in 0..3 && faceSlotHasColor[slot]) return facePressedBitmapPaints[slot]
        return when (button) {
            GamepadButton.L2 -> pressedTriggerBitmapPaintFor(TriggerSide.LEFT)
            GamepadButton.R2 -> pressedTriggerBitmapPaintFor(TriggerSide.RIGHT)
            else -> pressedBitmapPaint
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(routerTickRunnable)
        super.onDetachedFromWindow()
        if (motionInputBridge?.receiver === this) {
            motionInputBridge?.receiver = null
        }
        if (hardwareInputBridge?.receiver === this) {
            hardwareInputBridge?.receiver = null
        }
        if (surfaceResetBridge?.receiver === this) {
            surfaceResetBridge?.receiver = null
        }
        artCache.clear()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        motionInputBridge?.let { bridge ->
            bridge.receiver = this
            gyroDx = bridge.gyroDx
            gyroDy = bridge.gyroDy
            tiltSteerX = bridge.tiltSteerX
        }
        hardwareInputBridge?.let { bridge ->
            bridge.receiver = this
            hardwareInputMask = bridge.currentMask
        }
        surfaceResetBridge?.receiver = this
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resolveControls()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val density = resources.displayMetrics.density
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
        val unit = minOf(h, w * 9f / 16f)
        resolvedControls = l.controls.map { el ->
            val cw = (if (el is ControlElement.Stick) el.activeWidth() else el.width) * unit
            val ch = (if (el is ControlElement.Stick) el.activeHeight() else el.height) * unit
            val throwPx = if (el is ControlElement.Stick) {
                if (el.mode == StickMode.DYNAMIC) {
                    (el.throwRadius * unit).coerceAtLeast(36f)
                } else {
                    minOf(cw, ch) * 0.5f
                }
            } else {
                minOf(cw, ch) * 0.5f
            }
            ResolvedControl(
                element = el,
                cx = el.cx * w,
                cy = el.cy * h,
                width = cw,
                height = ch,
                throwRadiusPx = throwPx
            )
        }
        router.setControls(resolvedControls, w, h)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        val action = event.actionMasked
        val idx = event.actionIndex
        val nowMs = SystemClock.uptimeMillis()
        var changed = false

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val id = event.getPointerId(idx)
                changed = router.onPointerDown(id, event.getX(idx), event.getY(idx), resolvedControls, nowMs)
                if (changed) touchState = router.currentState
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
                    changed = router.commitPointerMoves(nowMs)
                    if (changed) touchState = router.currentState
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (action == MotionEvent.ACTION_UP) performClick()
                val id = event.getPointerId(idx)
                changed = router.onPointerUp(id, nowMs)
                if (changed) touchState = router.currentState
            }
            MotionEvent.ACTION_CANCEL -> {
                touchState = router.reset()
                changed = true
            }
        }

        if (changed) {
            if (router.lastHidStateChanged || action == MotionEvent.ACTION_CANCEL) {
                // Blend reset touchState with active non-touch inputs (Volume Keys, Shake, Tilt/Gyro)
                // so palm rejection / edge ACTION_CANCEL clears touch only without dropping held hardware keys
                effectiveState = applyMotionAndHardwareToState(touchState)
                // Transport-before-UI ordering
                transport?.submitState(effectiveState, event.eventTime, router.lastChangeWasDigitalEdge)
            }
            if (router.lastTriggeredFullTriggerHaptic) {
                haptics?.playTriggerFullTick()
            } else if (router.lastTriggeredDigitalHaptic) {
                haptics?.playDigitalPress()
            } else if (router.lastTriggeredAnalogHaptic) {
                haptics?.playAnalogTick()
            }
            invalidate()
        }
        syncRouterTickSchedule(nowMs)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val layout = gamepadLayout ?: return
        // OLED Ghost Mode: apply profile opacity during active play; automatically restore 100% whenever any overlay/editor is open
        val opacity = if (!interactive) {
            1.0f
        } else {
            (layout.clampedOpacity() * profileOverlayOpacity).coerceIn(GamepadProfile.MIN_OVERLAY_OPACITY, 1.0f)
        }
        val useLayer = opacity < 0.999f
        val saveId = if (useLayer) {
            canvas.saveLayerAlpha(
                0f, 0f, width.toFloat(), height.toFloat(),
                (opacity * 255f).toInt().coerceIn(1, 255)
            )
        } else {
            -1
        }

        // Pass 1: Background dynamic stick zones
        for (i in resolvedControls.indices) {
            val rc = resolvedControls[i]
            val el = rc.element
            if (el is ControlElement.Stick && el.mode == StickMode.DYNAMIC) {
                drawDynamicStickZone(canvas, rc, el)
            }
        }

        // Pass 2: Regular foreground controls
        for (i in resolvedControls.indices) {
            val rc = resolvedControls[i]
            when (val el = rc.element) {
                is ControlElement.Stick -> if (el.mode == StickMode.FIXED) drawFixedStick(canvas, i, rc, el, layout)
                is ControlElement.Dpad -> drawDpad(canvas, i, rc, layout)
                is ControlElement.DpadButton -> drawDpadButton(canvas, i, rc, el)
                is ControlElement.Button -> drawButton(canvas, i, rc, el, layout)
                is ControlElement.Trigger -> drawTrigger(canvas, i, rc, layout)
                is ControlElement.Cluster -> drawCluster(canvas, i, rc, el, layout)
                is ControlElement.ComboButton -> drawComboButton(canvas, i, rc, el)
                is ControlElement.TurboButton -> drawTurboButton(canvas, i, rc, el)
                is ControlElement.Touchpad -> drawTouchpad(canvas, i, rc, el)
            }
        }

        // Pass 3: Active spawned dynamic stick rings/caps and progressive trigger readouts
        drawActiveDynamicStick(canvas, router.leftDynamicStick, StickSide.LEFT, layout)
        drawActiveDynamicStick(canvas, router.rightDynamicStick, StickSide.RIGHT, layout)
        drawProgressiveReadout(canvas, router.leftProgressiveTrigger)
        drawProgressiveReadout(canvas, router.rightProgressiveTrigger)

        if (useLayer) {
            canvas.restoreToCount(saveId)
        }
    }

    private fun drawDynamicStickZone(canvas: Canvas, rc: ResolvedControl, el: ControlElement.Stick) {
        scratchRect.set(
            rc.cx - rc.width * 0.5f,
            rc.cy - rc.height * 0.5f,
            rc.cx + rc.width * 0.5f,
            rc.cy + rc.height * 0.5f
        )
        canvas.drawRoundRect(scratchRect, 18f, 18f, dynamicZonePaint)
        val tag = if (el.side == StickSide.LEFT) "LS" else "RS"
        glyphDrawer.drawFittedText(
            canvas, tag, rc.cx, rc.cy,
            minOf(rc.width, rc.height) * 0.14f,
            rc.width * 0.6f,
            dynamicZonePaint.color
        )
    }

    private fun drawStickStemAndShadow(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        capX: Float,
        capY: Float,
        wellRadius: Float,
        capRadius: Float
    ) {
        // Subtle recessed socket ring at well center
        canvas.drawCircle(centerX, centerY, wellRadius * 0.28f, stickSocketPaint)
        // Tactile stem collar parallax cue between socket and puck (no raw debug tether line)
        val stemX = centerX + (capX - centerX) * 0.42f
        val stemY = centerY + (capY - centerY) * 0.42f
        canvas.drawCircle(stemX, stemY, capRadius * 0.56f, stickStemPaint)
        // Soft drop shadow beneath the floating thumbstick puck
        canvas.drawCircle(
            capX + (capX - centerX) * 0.08f,
            capY + (capY - centerY) * 0.08f + capRadius * 0.12f,
            capRadius * 1.04f,
            stickShadowPaint
        )
    }

    private fun drawActiveDynamicStick(
        canvas: Canvas,
        state: DynamicStickVisualState,
        side: StickSide,
        layout: GamepadLayout
    ) {
        if (!state.active) return
        val r = state.throwRadiusPx
        val capR = r * 0.48f
        val useArt = layout.usesConsoleArt()
        val pack = layout.effectiveArtPack()
        if (useArt) {
            val wellBmp = artCache.getBitmap(ArtAssetCache.resolveStickWellRes(pack))
            val capBmp = artCache.getBitmap(ArtAssetCache.resolveStickCapRes(pack, side))
            if (wellBmp != null && capBmp != null) {
                scratchRect.set(state.anchorX - r, state.anchorY - r, state.anchorX + r, state.anchorY + r)
                canvas.drawBitmap(wellBmp, null, scratchRect, bitmapPaint)
                drawStickStemAndShadow(canvas, state.anchorX, state.anchorY, state.capX, state.capY, r, capR)
                scratchRect.set(state.capX - capR, state.capY - capR, state.capX + capR, state.capY + capR)
                canvas.drawBitmap(capBmp, null, scratchRect, pressedBitmapPaint)
                return
            }
        }
        canvas.drawCircle(state.anchorX, state.anchorY, r, fillRestPaint)
        canvas.drawCircle(state.anchorX, state.anchorY, r, strokePaint)
        drawStickStemAndShadow(canvas, state.anchorX, state.anchorY, state.capX, state.capY, r, capR)
        canvas.drawCircle(state.capX, state.capY, capR, fillPressedPaint)
        canvas.drawCircle(state.capX, state.capY, capR, strokePaint)
        canvas.drawCircle(state.capX, state.capY, capR * 0.64f, stickCapRimPaint)
    }

    private fun drawFixedStick(
        canvas: Canvas,
        controlIndex: Int,
        rc: ResolvedControl,
        el: ControlElement.Stick,
        layout: GamepadLayout
    ) {
        val r = minOf(rc.width, rc.height) * 0.5f
        val capR = r * 0.48f
        var ax = router.getControlStickX(controlIndex)
        var ay = router.getControlStickY(controlIndex)
        if (tiltConfig.enabled && tiltConfig.targetStick == el.side) {
            ax = when (tiltConfig.blendMode) {
                TiltBlendMode.OVERRIDE -> tiltSteerX.coerceIn(-1f, 1f)
                TiltBlendMode.FINE_TUNE -> (ax + tiltSteerX).coerceIn(-1f, 1f)
            }
        } else if (gyroConfig.enabled && gyroConfig.targetStick == el.side) {
            ax = (ax + gyroDx).coerceIn(-1f, 1f)
            ay = (ay + gyroDy).coerceIn(-1f, 1f)
        }
        val capX = rc.cx + ax * r * 0.62f
        val capY = rc.cy + ay * r * 0.62f
        val active = router.isControlActive(controlIndex) || ax != 0f || ay != 0f

        if (layout.usesConsoleArt()) {
            val pack = layout.effectiveArtPack()
            val wellBmp = artCache.getBitmap(ArtAssetCache.resolveStickWellRes(pack))
            val capBmp = artCache.getBitmap(ArtAssetCache.resolveStickCapRes(pack, el.side))
            if (wellBmp != null && capBmp != null) {
                scratchRect.set(rc.cx - r, rc.cy - r, rc.cx + r, rc.cy + r)
                canvas.drawBitmap(wellBmp, null, scratchRect, bitmapPaint)
                drawStickStemAndShadow(canvas, rc.cx, rc.cy, capX, capY, r, capR)
                scratchRect.set(capX - capR, capY - capR, capX + capR, capY + capR)
                canvas.drawBitmap(capBmp, null, scratchRect, if (active) pressedBitmapPaint else bitmapPaint)
                return
            }
        }

        canvas.drawCircle(rc.cx, rc.cy, r, fillRestPaint)
        canvas.drawCircle(rc.cx, rc.cy, r, strokePaint)
        drawStickStemAndShadow(canvas, rc.cx, rc.cy, capX, capY, r, capR)
        val capPaint = if (active) fillPressedPaint else fillRestPaint
        canvas.drawCircle(capX, capY, capR, capPaint)
        canvas.drawCircle(capX, capY, capR, strokePaint)
        // Concentric inner dish ring for tactile thumbstick depth
        canvas.drawCircle(capX, capY, capR * 0.62f, if (active) stickCapRimPaint else strokePaint)
    }

    private fun drawDpad(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, layout: GamepadLayout) {
        val r = minOf(rc.width, rc.height) * 0.5f
        val hat = router.getControlDpadHat(controlIndex)
        val northActive = hat == HatDirection.NORTH || hat == HatDirection.NORTH_EAST || hat == HatDirection.NORTH_WEST
        val southActive = hat == HatDirection.SOUTH || hat == HatDirection.SOUTH_EAST || hat == HatDirection.SOUTH_WEST
        val eastActive = hat == HatDirection.EAST || hat == HatDirection.NORTH_EAST || hat == HatDirection.SOUTH_EAST
        val westActive = hat == HatDirection.WEST || hat == HatDirection.NORTH_WEST || hat == HatDirection.SOUTH_WEST

        if (layout.usesConsoleArt()) {
            val pack = layout.effectiveArtPack()
            val baseBmp = artCache.getBitmap(ArtAssetCache.resolveDpadBaseRes(pack))
            val armBmp = artCache.getBitmap(ArtAssetCache.resolveDpadArmUpRes(pack))
            if (baseBmp != null) {
                scratchRect.set(rc.cx - r, rc.cy - r, rc.cx + r, rc.cy + r)
                canvas.drawBitmap(baseBmp, null, scratchRect, bitmapPaint)
                if (armBmp != null) {
                    if (northActive) drawRotatedBitmap(canvas, armBmp, rc.cx, rc.cy, r, 0f)
                    if (eastActive) drawRotatedBitmap(canvas, armBmp, rc.cx, rc.cy, r, 90f)
                    if (southActive) drawRotatedBitmap(canvas, armBmp, rc.cx, rc.cy, r, 180f)
                    if (westActive) drawRotatedBitmap(canvas, armBmp, rc.cx, rc.cy, r, 270f)
                }
                return
            }
        }

        val arm = r * 0.36f
        val corner = 12f
        // Render resting cross as a single unified path so the center hub never double-blends
        dpadPressedPath.reset()
        dpadPressedPath.addRoundRect(rc.cx - r, rc.cy - arm, rc.cx + r, rc.cy + arm, corner, corner, Path.Direction.CW)
        dpadPressedPath.addRoundRect(rc.cx - arm, rc.cy - r, rc.cx + arm, rc.cy + r, corner, corner, Path.Direction.CW)
        canvas.drawPath(dpadPressedPath, fillRestPaint)

        // Render all active cardinal arms in ONE unified path draw so diagonals never stack or double-brighten
        if (northActive || southActive || westActive || eastActive) {
            dpadPressedPath.reset()
            if (northActive) dpadPressedPath.addRoundRect(rc.cx - arm, rc.cy - r, rc.cx + arm, rc.cy, corner, corner, Path.Direction.CW)
            if (southActive) dpadPressedPath.addRoundRect(rc.cx - arm, rc.cy, rc.cx + arm, rc.cy + r, corner, corner, Path.Direction.CW)
            if (westActive) dpadPressedPath.addRoundRect(rc.cx - r, rc.cy - arm, rc.cx, rc.cy + arm, corner, corner, Path.Direction.CW)
            if (eastActive) dpadPressedPath.addRoundRect(rc.cx, rc.cy - arm, rc.cx + r, rc.cy + arm, corner, corner, Path.Direction.CW)
            canvas.drawPath(dpadPressedPath, fillPressedPaint)
        }

        canvas.drawCircle(rc.cx, rc.cy, r * 0.20f, strokePaint)

        // Subtle directional arrows on all 4 arms
        val arrowSize = arm * 0.36f
        val arrowOffset = r * 0.66f
        glyphDrawer.drawDpadArrow(canvas, DpadArm.UP, rc.cx, rc.cy - arrowOffset, arrowSize, if (northActive) pressedLabelColor else restLabelColor)
        glyphDrawer.drawDpadArrow(canvas, DpadArm.DOWN, rc.cx, rc.cy + arrowOffset, arrowSize, if (southActive) pressedLabelColor else restLabelColor)
        glyphDrawer.drawDpadArrow(canvas, DpadArm.LEFT, rc.cx - arrowOffset, rc.cy, arrowSize, if (westActive) pressedLabelColor else restLabelColor)
        glyphDrawer.drawDpadArrow(canvas, DpadArm.RIGHT, rc.cx + arrowOffset, rc.cy, arrowSize, if (eastActive) pressedLabelColor else restLabelColor)
    }

    private fun drawRotatedBitmap(
        canvas: Canvas,
        bmp: android.graphics.Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        angleDeg: Float
    ) {
        canvas.withSave {
            if (angleDeg != 0f) {
                rotate(angleDeg, cx, cy)
            }
            scratchRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
            drawBitmap(bmp, null, scratchRect, bitmapPaint)
        }
    }

    private fun drawDpadButton(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, el: ControlElement.DpadButton) {
        val active = router.isControlActive(controlIndex)
        val fill = if (active) fillPressedPaint else fillRestPaint
        val radius = minOf(rc.width, rc.height) * 0.25f
        scratchRect.set(rc.cx - rc.width * 0.5f, rc.cy - rc.height * 0.5f, rc.cx + rc.width * 0.5f, rc.cy + rc.height * 0.5f)
        canvas.drawRoundRect(scratchRect, radius, radius, fill)
        canvas.drawRoundRect(scratchRect, radius, radius, strokePaint)
        glyphDrawer.drawDpadArrow(
            canvas, el.arm, rc.cx, rc.cy,
            minOf(rc.width, rc.height) * 0.22f,
            if (active) pressedLabelColor else restLabelColor
        )
    }

    private fun drawButton(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, el: ControlElement.Button, layout: GamepadLayout) {
        val pressed = router.isControlActive(controlIndex) || VolumeKeyMapper.isButtonPressed(hardwareInputMask, el.button)
        val minDim = minOf(rc.width, rc.height)
        val pack = layout.effectiveArtPack()

        if (layout.usesConsoleArt()) {
            val artSpec = ArtAssetCache.resolveButtonArt(pack, el.button, layout.useIconicFaceColors, el.label)
            val bmp = artSpec?.let { artCache.getBitmap(it.resId) }
            if (artSpec != null && bmp != null) {
                val paint = if (pressed) pressedBitmapPaintFor(el.button) else bitmapPaint
                if (el.resolvesAsRectangular()) {
                    scratchRect.set(rc.cx - rc.width * 0.5f, rc.cy - rc.height * 0.5f, rc.cx + rc.width * 0.5f, rc.cy + rc.height * 0.5f)
                    canvas.drawBitmap(bmp, null, scratchRect, paint)
                    if (!artSpec.includesGlyph) {
                        glyphDrawer.drawButtonGlyph(
                            canvas, el.button, el.label, layout.glyphStyle,
                            rc.cx, rc.cy, minDim * 0.5f, rc.width * 0.78f,
                            Color.WHITE, layout.theme.pressedFillArgb, pressed
                        )
                    }
                } else {
                    val r = minDim * 0.5f
                    scratchRect.set(rc.cx - r, rc.cy - r, rc.cx + r, rc.cy + r)
                    canvas.drawBitmap(bmp, null, scratchRect, paint)
                    if (!artSpec.includesGlyph) {
                        glyphDrawer.drawButtonGlyph(
                            canvas, el.button, el.label, layout.glyphStyle,
                            rc.cx, rc.cy, r, r * 1.55f,
                            Color.WHITE, layout.theme.pressedFillArgb, pressed
                        )
                    }
                }
                return
            }
        }

        val faceSlot = FaceButtonColors.faceSlotIndex(el.button)
        val hasClassicFaceColor = faceSlot in 0..3 && faceSlotHasColor[faceSlot]
        val fill = when {
            pressed && hasClassicFaceColor -> facePressedFillPaints[faceSlot]
            pressed -> fillPressedPaint
            else -> fillRestPaint
        }
        val contentColor = when {
            pressed && hasClassicFaceColor -> facePressedGlyphColors[faceSlot]
            pressed -> pressedLabelColor
            hasClassicFaceColor -> faceIdleAccents[faceSlot]
            else -> restLabelColor
        }
        val activeStrokePaint = when {
            pressed && hasClassicFaceColor -> facePressedStrokePaints[faceSlot]
            hasClassicFaceColor -> {
                iconicStrokePaint.color = faceIdleAccents[faceSlot]
                iconicStrokePaint
            }
            else -> strokePaint
        }

        if (el.resolvesAsRectangular()) {
            scratchRect.set(rc.cx - rc.width * 0.5f, rc.cy - rc.height * 0.5f, rc.cx + rc.width * 0.5f, rc.cy + rc.height * 0.5f)
            val corner = minOf(rc.width, rc.height) * 0.35f
            canvas.drawRoundRect(scratchRect, corner, corner, fill)
            canvas.drawRoundRect(scratchRect, corner, corner, activeStrokePaint)
            glyphDrawer.drawButtonGlyph(
                canvas, el.button, el.label, layout.glyphStyle,
                rc.cx, rc.cy, minDim * 0.5f, rc.width * 0.80f,
                contentColor, layout.theme.pressedFillArgb, pressed
            )
        } else {
            val r = minDim * 0.5f
            canvas.drawCircle(rc.cx, rc.cy, r, fill)
            canvas.drawCircle(rc.cx, rc.cy, r, activeStrokePaint)
            glyphDrawer.drawButtonGlyph(
                canvas, el.button, el.label, layout.glyphStyle,
                rc.cx, rc.cy, r, r * 1.65f,
                contentColor, layout.theme.pressedFillArgb, pressed
            )
        }
    }

    private fun drawTrigger(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, layout: GamepadLayout) {
        val el = rc.element as ControlElement.Trigger
        val touchNorm = router.getControlTriggerValue(controlIndex)
        val hwNorm = if (VolumeKeyMapper.isTriggerPressed(hardwareInputMask, el.side)) 1f else 0f
        val valNorm = maxOf(touchNorm, hwNorm)
        val pressed = valNorm > 0f
        scratchRect.set(rc.cx - rc.width * 0.5f, rc.cy - rc.height * 0.5f, rc.cx + rc.width * 0.5f, rc.cy + rc.height * 0.5f)

        val triggerPressedBmpPaint = pressedTriggerBitmapPaintFor(el.side)
        val verticalAnalogFill = triggerProfileConfig.modeFor(el.side) == TriggerMode.PROGRESSIVE
        if (layout.usesConsoleArt()) {
            val bmp = artCache.getBitmap(ArtAssetCache.resolveTriggerArtRes(layout.effectiveArtPack(), el.side))
            if (bmp != null) {
                canvas.drawBitmap(bmp, null, scratchRect, if (valNorm >= 0.99f) triggerPressedBmpPaint else bitmapPaint)
                if (pressed && valNorm < 0.99f) {
                    canvas.withSave {
                        if (verticalAnalogFill) {
                            clipRect(
                                scratchRect.left,
                                scratchRect.top,
                                scratchRect.right,
                                scratchRect.top + scratchRect.height() * valNorm
                            )
                        } else {
                            clipRect(
                                scratchRect.left,
                                scratchRect.top,
                                scratchRect.left + scratchRect.width() * valNorm,
                                scratchRect.bottom
                            )
                        }
                        drawBitmap(bmp, null, scratchRect, triggerPressedBmpPaint)
                    }
                }
                glyphDrawer.drawFittedText(
                    canvas, el.label, rc.cx, rc.cy,
                    minOf(rc.width, rc.height) * 0.36f,
                    rc.width * 0.78f,
                    Color.WHITE
                )
                return
            }
        }

        val triggerFillPaint = pressedTriggerFillPaintFor(el.side)
        canvas.drawRoundRect(scratchRect, rc.height * 0.35f, rc.height * 0.35f, fillRestPaint)
        if (pressed) {
            if (valNorm >= 0.99f) {
                canvas.drawRoundRect(scratchRect, rc.height * 0.35f, rc.height * 0.35f, triggerFillPaint)
            } else {
                // Visual analog fill bar proportional to pull depth (vertical for Analog Slide, horizontal for progressive)
                canvas.withSave {
                    if (verticalAnalogFill) {
                        clipRect(
                            scratchRect.left,
                            scratchRect.top,
                            scratchRect.right,
                            scratchRect.top + scratchRect.height() * valNorm
                        )
                    } else {
                        clipRect(
                            scratchRect.left,
                            scratchRect.top,
                            scratchRect.left + scratchRect.width() * valNorm,
                            scratchRect.bottom
                        )
                    }
                    drawRoundRect(scratchRect, rc.height * 0.35f, rc.height * 0.35f, triggerFillPaint)
                }
            }
        }
        canvas.drawRoundRect(scratchRect, rc.height * 0.35f, rc.height * 0.35f, pressedTriggerStrokePaintFor(el.side, pressed))
        glyphDrawer.drawFittedText(
            canvas, el.label, rc.cx, rc.cy,
            minOf(rc.width, rc.height) * 0.38f,
            rc.width * 0.80f,
            if (valNorm > 0.5f) pressedTriggerLabelColorFor(el.side) else restLabelColor
        )
    }

    private fun drawProgressiveReadout(canvas: Canvas, prog: ProgressiveTriggerVisualState) {
        if (!prog.active || prog.controlIndex !in resolvedControls.indices) return
        val rc = resolvedControls[prog.controlIndex]
        val density = resources.displayMetrics.density
        pillTextPaint.textSize = 13f * density
        // Fixed width for 3 digits ("255") so the pill never twitches horizontally
        val fixedTextWidth = pillTextPaint.measureText("255")
        val pillW = fixedTextWidth + 20f * density
        val pillH = 24f * density
        val gap = 8f * density

        val belowTop = rc.cy + rc.height * 0.5f + gap
        val pillTop = if (belowTop + pillH <= height - 4f * density) {
            belowTop
        } else {
            (rc.cy - rc.height * 0.5f - gap - pillH).coerceAtLeast(4f * density)
        }
        val pillLeft = (rc.cx - pillW * 0.5f).coerceIn(4f * density, (width - pillW - 4f * density).coerceAtLeast(4f * density))
        scratchRect.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
        canvas.drawRoundRect(scratchRect, pillH * 0.5f, pillH * 0.5f, pillBgPaint)
        canvas.drawRoundRect(scratchRect, pillH * 0.5f, pillH * 0.5f, strokePaint)
        canvas.drawText(
            RAW_TRIGGER_STRINGS[prog.rawValue.coerceIn(0, 255)],
            scratchRect.centerX(),
            scratchRect.centerY() + pillTextPaint.textSize * 0.35f,
            pillTextPaint
        )
    }

    private fun drawCluster(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, el: ControlElement.Cluster, layout: GamepadLayout) {
        val minDim = minOf(rc.width, rc.height)
        val useArt = layout.usesConsoleArt()
        val pack = layout.effectiveArtPack()
        for (i in el.members.indices) {
            val m = el.members[i]
            val mx = rc.cx + m.relX * rc.width
            val my = rc.cy + m.relY * rc.height
            val pressed = router.isClusterMemberActive(controlIndex, i)

            when (m.kind) {
                ClusterMemberKind.DPAD_ARM -> {
                    val mw = m.relWidth?.let { it * rc.width } ?: (m.relRadius * 2f * minDim)
                    val mh = m.relHeight?.let { it * rc.height } ?: (m.relRadius * 2f * minDim)
                    val corner = minOf(mw, mh) * 0.25f
                    scratchRect.set(mx - mw * 0.5f, my - mh * 0.5f, mx + mw * 0.5f, my + mh * 0.5f)
                    canvas.drawRoundRect(scratchRect, corner, corner, if (pressed) fillPressedPaint else fillRestPaint)
                    canvas.drawRoundRect(scratchRect, corner, corner, strokePaint)
                    val arm = m.dpadArm ?: DpadArm.UP
                    glyphDrawer.drawDpadArrow(
                        canvas, arm, mx, my,
                        minOf(mw, mh) * 0.22f,
                        if (pressed) pressedLabelColor else restLabelColor
                    )
                }
                ClusterMemberKind.TRIGGER -> {
                    val mw = m.relWidth?.let { it * rc.width } ?: (m.relRadius * 2f * minDim)
                    val mh = m.relHeight?.let { it * rc.height } ?: (m.relRadius * 2f * minDim)
                    val side = m.triggerSide ?: TriggerSide.LEFT
                    val verticalAnalogFill = triggerProfileConfig.modeFor(side) == TriggerMode.PROGRESSIVE
                    val isAnalogTrigger = verticalAnalogFill || m.triggerMode == TriggerMode.PROGRESSIVE
                    val touchNorm = if (pressed) {
                        router.getControlTriggerValue(controlIndex).coerceAtLeast(if (!isAnalogTrigger) 1f else 0f)
                    } else {
                        0f
                    }
                    val hwNorm = if (VolumeKeyMapper.isTriggerPressed(hardwareInputMask, side)) 1f else 0f
                    val valNorm = maxOf(touchNorm, hwNorm)
                    scratchRect.set(mx - mw * 0.5f, my - mh * 0.5f, mx + mw * 0.5f, my + mh * 0.5f)
                    val trigPressedBmpPaint = pressedTriggerBitmapPaintFor(side)
                    val trigBmp = if (useArt) artCache.getBitmap(ArtAssetCache.resolveTriggerArtRes(pack, side)) else null
                    if (trigBmp != null) {
                        canvas.drawBitmap(trigBmp, null, scratchRect, if (valNorm >= 0.99f) trigPressedBmpPaint else bitmapPaint)
                        if (valNorm > 0f && valNorm < 0.99f) {
                            canvas.withSave {
                                if (verticalAnalogFill) {
                                    clipRect(scratchRect.left, scratchRect.top, scratchRect.right, scratchRect.top + scratchRect.height() * valNorm)
                                } else {
                                    clipRect(scratchRect.left, scratchRect.top, scratchRect.left + scratchRect.width() * valNorm, scratchRect.bottom)
                                }
                                drawBitmap(trigBmp, null, scratchRect, trigPressedBmpPaint)
                            }
                        }
                        glyphDrawer.drawFittedText(canvas, m.label, mx, my, minOf(mw, mh) * 0.36f, mw * 0.78f, Color.WHITE)
                    } else {
                        val corner = minOf(mw, mh) * 0.35f
                        val trigFillPaint = pressedTriggerFillPaintFor(side)
                        canvas.drawRoundRect(scratchRect, corner, corner, fillRestPaint)
                        if (valNorm > 0f) {
                            if (valNorm >= 0.99f) {
                                canvas.drawRoundRect(scratchRect, corner, corner, trigFillPaint)
                            } else {
                                canvas.withSave {
                                    if (verticalAnalogFill) {
                                        clipRect(scratchRect.left, scratchRect.top, scratchRect.right, scratchRect.top + scratchRect.height() * valNorm)
                                    } else {
                                        clipRect(scratchRect.left, scratchRect.top, scratchRect.left + scratchRect.width() * valNorm, scratchRect.bottom)
                                    }
                                    drawRoundRect(scratchRect, corner, corner, trigFillPaint)
                                }
                            }
                        }
                        canvas.drawRoundRect(scratchRect, corner, corner, pressedTriggerStrokePaintFor(side, valNorm > 0f))
                        glyphDrawer.drawFittedText(
                            canvas, m.label, mx, my,
                            minOf(mw, mh) * 0.38f, mw * 0.80f,
                            if (valNorm > 0.5f) pressedTriggerLabelColorFor(side) else restLabelColor
                        )
                    }
                }
                ClusterMemberKind.BUTTON -> {
                    val btnPressed = pressed || VolumeKeyMapper.isButtonPressed(hardwareInputMask, m.button)
                    val isRect = m.isRectangularMember()
                    val mw = m.relWidth?.let { it * rc.width } ?: (m.relRadius * 2f * minDim)
                    val mh = m.relHeight?.let { it * rc.height } ?: (m.relRadius * 2f * minDim)
                    val mr = minOf(mw, mh) * 0.5f

                    if (useArt) {
                        val artSpec = ArtAssetCache.resolveButtonArt(pack, m.button, layout.useIconicFaceColors, m.label)
                        val bmp = artSpec?.let { artCache.getBitmap(it.resId) }
                        if (artSpec != null && bmp != null) {
                            if (isRect) {
                                scratchRect.set(mx - mw * 0.5f, my - mh * 0.5f, mx + mw * 0.5f, my + mh * 0.5f)
                            } else {
                                scratchRect.set(mx - mr, my - mr, mx + mr, my + mr)
                            }
                            canvas.drawBitmap(bmp, null, scratchRect, if (btnPressed) pressedBitmapPaintFor(m.button) else bitmapPaint)
                            if (!artSpec.includesGlyph) {
                                glyphDrawer.drawButtonGlyph(
                                    canvas, m.button, m.label, layout.glyphStyle,
                                    mx, my, mr, (if (isRect) mw * 0.78f else mr * 1.55f),
                                    Color.WHITE, layout.theme.pressedFillArgb, btnPressed
                                )
                            }
                            continue
                        }
                    }

                    val faceSlot = FaceButtonColors.faceSlotIndex(m.button)
                    val hasClassicFaceColor = faceSlot in 0..3 && faceSlotHasColor[faceSlot]
                    val fillPaint = when {
                        btnPressed && hasClassicFaceColor -> facePressedFillPaints[faceSlot]
                        btnPressed -> fillPressedPaint
                        else -> fillRestPaint
                    }
                    val contentColor = when {
                        btnPressed && hasClassicFaceColor -> facePressedGlyphColors[faceSlot]
                        btnPressed -> pressedLabelColor
                        hasClassicFaceColor -> faceIdleAccents[faceSlot]
                        else -> restLabelColor
                    }
                    val activeStrokePaint = when {
                        btnPressed && hasClassicFaceColor -> facePressedStrokePaints[faceSlot]
                        hasClassicFaceColor -> {
                            iconicStrokePaint.color = faceIdleAccents[faceSlot]
                            iconicStrokePaint
                        }
                        else -> strokePaint
                    }

                    if (isRect) {
                        scratchRect.set(mx - mw * 0.5f, my - mh * 0.5f, mx + mw * 0.5f, my + mh * 0.5f)
                        val corner = minOf(mw, mh) * 0.35f
                        canvas.drawRoundRect(scratchRect, corner, corner, fillPaint)
                        canvas.drawRoundRect(scratchRect, corner, corner, activeStrokePaint)
                        glyphDrawer.drawButtonGlyph(
                            canvas, m.button, m.label, layout.glyphStyle,
                            mx, my, mr, mw * 0.80f,
                            contentColor, layout.theme.pressedFillArgb, btnPressed
                        )
                    } else {
                        canvas.drawCircle(mx, my, mr, fillPaint)
                        canvas.drawCircle(mx, my, mr, activeStrokePaint)
                        glyphDrawer.drawButtonGlyph(
                            canvas, m.button, m.label, layout.glyphStyle,
                            mx, my, mr, mr * 1.65f,
                            contentColor, layout.theme.pressedFillArgb, btnPressed
                        )
                    }
                }
            }
        }
    }

    private fun drawComboButton(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, el: ControlElement.ComboButton) {
        val pressed = router.isControlActive(controlIndex)
        val fill = if (pressed) fillPressedPaint else fillRestPaint
        val labelColor = if (pressed) pressedLabelColor else restLabelColor
        val minDim = minOf(rc.width, rc.height)

        if (el.isRectangular) {
            scratchRect.set(rc.cx - rc.width * 0.5f, rc.cy - rc.height * 0.5f, rc.cx + rc.width * 0.5f, rc.cy + rc.height * 0.5f)
            val corner = minDim * 0.30f
            canvas.drawRoundRect(scratchRect, corner, corner, fill)
            canvas.drawRoundRect(scratchRect, corner, corner, strokePaint)
        } else {
            val r = minDim * 0.5f
            canvas.drawCircle(rc.cx, rc.cy, r, fill)
            canvas.drawCircle(rc.cx, rc.cy, r, strokePaint)
        }

        glyphDrawer.drawFittedText(
            canvas, el.label, rc.cx, rc.cy - minDim * 0.08f,
            minDim * 0.32f, rc.width * 0.82f, labelColor
        )
        badgeTextPaint.textSize = (minDim * 0.16f).coerceAtLeast(10f)
        canvas.drawText("COMBO", rc.cx, rc.cy + minDim * 0.30f, badgeTextPaint)
    }

    private fun drawTurboButton(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, el: ControlElement.TurboButton) {
        val held = router.isControlActive(controlIndex)
        val pulseHigh = router.isTurboPulseHigh(controlIndex)
        val fill = if (pulseHigh) fillPressedPaint else fillRestPaint
        val labelColor = if (pulseHigh) pressedLabelColor else restLabelColor
        val minDim = minOf(rc.width, rc.height)

        if (el.isRectangular) {
            scratchRect.set(rc.cx - rc.width * 0.5f, rc.cy - rc.height * 0.5f, rc.cx + rc.width * 0.5f, rc.cy + rc.height * 0.5f)
            val corner = minDim * 0.30f
            canvas.drawRoundRect(scratchRect, corner, corner, fill)
            canvas.drawRoundRect(scratchRect, corner, corner, if (held) iconicStrokePaint.also { it.color = Color.rgb(138, 180, 248) } else strokePaint)
        } else {
            val r = minDim * 0.5f
            canvas.drawCircle(rc.cx, rc.cy, r, fill)
            canvas.drawCircle(rc.cx, rc.cy, r, if (held) iconicStrokePaint.also { it.color = Color.rgb(138, 180, 248) } else strokePaint)
        }

        glyphDrawer.drawFittedText(
            canvas, el.label, rc.cx, rc.cy - minDim * 0.08f,
            minDim * 0.32f, rc.width * 0.80f, labelColor
        )
        badgeTextPaint.textSize = (minDim * 0.16f).coerceAtLeast(10f)
        val rateIdx = el.clampedRateHz().coerceIn(0, TURBO_RATE_STRINGS.lastIndex)
        canvas.drawText(TURBO_RATE_STRINGS[rateIdx], rc.cx, rc.cy + minDim * 0.30f, badgeTextPaint)
    }

    private fun drawTouchpad(canvas: Canvas, controlIndex: Int, rc: ResolvedControl, el: ControlElement.Touchpad) {
        val touched = router.isControlActive(controlIndex)
        val flashKind = router.getTouchpadFlashKind(controlIndex)
        val left = rc.cx - rc.width * 0.5f
        val top = rc.cy - rc.height * 0.5f
        val right = rc.cx + rc.width * 0.5f
        val bottom = rc.cy + rc.height * 0.5f
        val corner = minOf(rc.width, rc.height) * 0.14f

        scratchRect.set(left, top, right, bottom)
        canvas.drawRoundRect(scratchRect, corner, corner, fillRestPaint)

        // Subtle tactile dot pattern across the touchpad surface (zero allocations)
        val cols = 5
        val rows = 3
        val dotR = (minOf(rc.width, rc.height) * 0.018f).coerceIn(1.5f, 4f)
        for (r in 1..rows) {
            val py = top + rc.height * (r.toFloat() / (rows + 1))
            for (c in 1..cols) {
                val px = left + rc.width * (c.toFloat() / (cols + 1))
                canvas.drawCircle(px, py, dotR, touchpadDotPaint)
            }
        }

        // Subtle visual feedback flash on active tap or swipe direction
        when (flashKind) {
            TouchRouter.TOUCHPAD_FLASH_TAP, TouchRouter.TOUCHPAD_FLASH_TWO_TAP -> {
                scratchRect.set(left, top, right, bottom)
                canvas.drawRoundRect(scratchRect, corner, corner, touchpadFlashPaint)
            }
            TouchRouter.TOUCHPAD_FLASH_UP -> {
                scratchRect.set(left, top, right, top + rc.height * 0.34f)
                canvas.drawRoundRect(scratchRect, corner, corner, touchpadFlashPaint)
            }
            TouchRouter.TOUCHPAD_FLASH_DOWN -> {
                scratchRect.set(left, bottom - rc.height * 0.34f, right, bottom)
                canvas.drawRoundRect(scratchRect, corner, corner, touchpadFlashPaint)
            }
            TouchRouter.TOUCHPAD_FLASH_LEFT -> {
                scratchRect.set(left, top, left + rc.width * 0.34f, bottom)
                canvas.drawRoundRect(scratchRect, corner, corner, touchpadFlashPaint)
            }
            TouchRouter.TOUCHPAD_FLASH_RIGHT -> {
                scratchRect.set(right - rc.width * 0.34f, top, right, bottom)
                canvas.drawRoundRect(scratchRect, corner, corner, touchpadFlashPaint)
            }
        }

        scratchRect.set(left, top, right, bottom)
        val borderPaint = if (touched || flashKind != TouchRouter.TOUCHPAD_FLASH_NONE) {
            iconicStrokePaint.also { it.color = Color.rgb(138, 180, 248) }
        } else {
            strokePaint
        }
        canvas.drawRoundRect(scratchRect, corner, corner, borderPaint)

        glyphDrawer.drawFittedText(
            canvas, el.label, rc.cx, rc.cy,
            minOf(rc.width, rc.height) * 0.22f,
            rc.width * 0.78f,
            if (flashKind != TouchRouter.TOUCHPAD_FLASH_NONE) pressedLabelColor else restLabelColor
        )
    }

    companion object {
        // Pre-allocated lookup tables so onDraw allocates zero Strings at 120 Hz
        private val RAW_TRIGGER_STRINGS = Array(256) { it.toString() }
        private val TURBO_RATE_STRINGS = Array(21) { "${it}Hz" }
    }
}
