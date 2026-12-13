package io.github.pilarpaladin.easypad.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import io.github.pilarpaladin.easypad.model.DpadArm
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GlyphStyle

/**
 * Zero-allocation Canvas vector emblem & glyph renderer for EasyPad controls.
 * Reuses internal Path/Paint/RectF instances so 120 Hz draws allocate nothing.
 */
class VectorGlyphDrawer {
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val path = Path()
    private val rect = RectF()

    fun drawButtonGlyph(
        canvas: Canvas,
        button: GamepadButton,
        label: String,
        glyphStyle: GlyphStyle,
        cx: Float,
        cy: Float,
        radius: Float,
        maxWidth: Float,
        contentColor: Int,
        accentColor: Int,
        pressed: Boolean
    ) {
        if (glyphStyle == GlyphStyle.MINIMAL_TEXT) {
            drawFittedText(canvas, label, cx, cy, radius * 0.72f, maxWidth, contentColor)
            return
        }

        when (button) {
            GamepadButton.GUIDE -> drawHomeEmblem(canvas, glyphStyle, cx, cy, radius, contentColor, accentColor, pressed)
            GamepadButton.BACK -> drawBackGlyph(canvas, glyphStyle, cx, cy, radius, contentColor)
            GamepadButton.START -> drawStartGlyph(canvas, glyphStyle, cx, cy, radius, contentColor)
            GamepadButton.SHARE -> drawShareGlyph(canvas, cx, cy, radius, contentColor)
            GamepadButton.SOUTH, GamepadButton.EAST, GamepadButton.NORTH, GamepadButton.WEST -> {
                if (glyphStyle == GlyphStyle.PLAYSTATION) {
                    drawPlayStationFaceGlyph(canvas, button, cx, cy, radius, contentColor)
                } else {
                    drawFittedText(canvas, label, cx, cy, radius * 0.82f, maxWidth, contentColor)
                }
            }
            else -> drawFittedText(canvas, label, cx, cy, radius * 0.72f, maxWidth, contentColor)
        }
    }

    fun drawDpadArrow(
        canvas: Canvas,
        arm: DpadArm,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int
    ) {
        fillPaint.color = color
        path.reset()
        when (arm) {
            DpadArm.UP -> {
                path.moveTo(cx, cy - size)
                path.lineTo(cx + size * 0.85f, cy + size * 0.65f)
                path.lineTo(cx - size * 0.85f, cy + size * 0.65f)
            }
            DpadArm.DOWN -> {
                path.moveTo(cx, cy + size)
                path.lineTo(cx + size * 0.85f, cy - size * 0.65f)
                path.lineTo(cx - size * 0.85f, cy - size * 0.65f)
            }
            DpadArm.LEFT -> {
                path.moveTo(cx - size, cy)
                path.lineTo(cx + size * 0.65f, cy - size * 0.85f)
                path.lineTo(cx + size * 0.65f, cy + size * 0.85f)
            }
            DpadArm.RIGHT -> {
                path.moveTo(cx + size, cy)
                path.lineTo(cx - size * 0.65f, cy - size * 0.85f)
                path.lineTo(cx - size * 0.65f, cy + size * 0.85f)
            }
        }
        path.close()
        canvas.drawPath(path, fillPaint)
    }

    fun drawFittedText(
        canvas: Canvas,
        label: String,
        cx: Float,
        cy: Float,
        desiredSize: Float,
        maxWidth: Float,
        color: Int
    ) {
        textPaint.color = color
        textPaint.textSize = desiredSize
        val measured = textPaint.measureText(label)
        if (measured > maxWidth && measured > 0f) {
            textPaint.textSize = desiredSize * (maxWidth / measured)
        }
        canvas.drawText(label, cx, cy + textPaint.textSize * 0.35f, textPaint)
    }

    private fun drawHomeEmblem(
        canvas: Canvas,
        style: GlyphStyle,
        cx: Float,
        cy: Float,
        radius: Float,
        contentColor: Int,
        accentColor: Int,
        pressed: Boolean
    ) {
        when (style) {
            GlyphStyle.XBOX -> {
                // Original Xbox-inspired glowing sphere + curved crossed X-arcs
                val innerR = radius * 0.70f
                val glowColor = if (pressed) contentColor else accentColor
                strokePaint.color = glowColor
                strokePaint.strokeWidth = (radius * 0.11f).coerceAtLeast(2.5f)
                canvas.drawCircle(cx, cy, innerR, strokePaint)

                // Top-left to bottom-right curved arc
                path.reset()
                path.moveTo(cx - innerR * 0.56f, cy - innerR * 0.58f)
                path.quadTo(cx, cy - innerR * 0.08f, cx + innerR * 0.58f, cy + innerR * 0.54f)
                canvas.drawPath(path, strokePaint)

                // Top-right to bottom-left curved arc
                path.reset()
                path.moveTo(cx + innerR * 0.56f, cy - innerR * 0.58f)
                path.quadTo(cx, cy - innerR * 0.08f, cx - innerR * 0.58f, cy + innerR * 0.54f)
                canvas.drawPath(path, strokePaint)
            }
            GlyphStyle.PLAYSTATION -> {
                // Original PlayStation-inspired geometric emblem (vertical pillar + curved crest + perspective base)
                val s = radius * 0.56f
                strokePaint.color = contentColor
                strokePaint.strokeWidth = (radius * 0.11f).coerceAtLeast(2.5f)

                // Vertical spine + top loop
                path.reset()
                path.moveTo(cx - s * 0.10f, cy + s * 0.65f)
                path.lineTo(cx - s * 0.10f, cy - s * 0.65f)
                path.quadTo(cx + s * 0.58f, cy - s * 0.58f, cx + s * 0.42f, cy - s * 0.05f)
                path.lineTo(cx - s * 0.10f, cy + s * 0.05f)
                canvas.drawPath(path, strokePaint)

                // Sweeping isometric base wave
                path.reset()
                path.moveTo(cx - s * 0.72f, cy + s * 0.48f)
                path.quadTo(cx - s * 0.30f, cy + s * 0.22f, cx + s * 0.08f, cy + s * 0.44f)
                path.quadTo(cx + s * 0.48f, cy + s * 0.66f, cx + s * 0.74f, cy + s * 0.34f)
                canvas.drawPath(path, strokePaint)
            }
            GlyphStyle.NINTENDO -> {
                // Original Nintendo-inspired clean house emblem
                val s = radius * 0.52f
                strokePaint.color = contentColor
                strokePaint.strokeWidth = (radius * 0.11f).coerceAtLeast(2.5f)

                // Roof
                path.reset()
                path.moveTo(cx - s * 0.85f, cy - s * 0.05f)
                path.lineTo(cx, cy - s * 0.78f)
                path.lineTo(cx + s * 0.85f, cy - s * 0.05f)
                canvas.drawPath(path, strokePaint)

                // House body
                path.reset()
                path.moveTo(cx - s * 0.58f, cy - s * 0.05f)
                path.lineTo(cx - s * 0.58f, cy + s * 0.68f)
                path.lineTo(cx + s * 0.58f, cy + s * 0.68f)
                path.lineTo(cx + s * 0.58f, cy - s * 0.05f)
                canvas.drawPath(path, strokePaint)
            }
            GlyphStyle.MINIMAL_TEXT -> Unit
        }
    }

    private fun drawBackGlyph(
        canvas: Canvas,
        style: GlyphStyle,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int
    ) {
        val s = radius * 0.46f
        strokePaint.color = color
        strokePaint.strokeWidth = (radius * 0.12f).coerceAtLeast(2f)

        when (style) {
            GlyphStyle.XBOX -> {
                // Overlapping windows (View icon)
                rect.set(cx - s * 0.85f, cy - s * 0.75f, cx + s * 0.20f, cy + s * 0.20f)
                canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, strokePaint)
                rect.set(cx - s * 0.20f, cy - s * 0.20f, cx + s * 0.85f, cy + s * 0.75f)
                canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, strokePaint)
            }
            GlyphStyle.PLAYSTATION -> {
                // 3 radiating burst lines (Create icon)
                canvas.drawLine(cx, cy - s * 0.75f, cx, cy - s * 0.15f, strokePaint)
                canvas.drawLine(cx - s * 0.65f, cy - s * 0.45f, cx - s * 0.22f, cy - s * 0.02f, strokePaint)
                canvas.drawLine(cx + s * 0.65f, cy - s * 0.45f, cx + s * 0.22f, cy - s * 0.02f, strokePaint)
            }
            GlyphStyle.NINTENDO -> {
                // Crisp minus bar
                strokePaint.strokeWidth = (radius * 0.18f).coerceAtLeast(3f)
                canvas.drawLine(cx - s * 0.75f, cy, cx + s * 0.75f, cy, strokePaint)
            }
            GlyphStyle.MINIMAL_TEXT -> Unit
        }
    }

    private fun drawStartGlyph(
        canvas: Canvas,
        style: GlyphStyle,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int
    ) {
        val s = radius * 0.48f
        strokePaint.color = color
        when (style) {
            GlyphStyle.XBOX, GlyphStyle.PLAYSTATION -> {
                // Three crisp horizontal bars (Menu / Options)
                strokePaint.strokeWidth = (radius * 0.13f).coerceAtLeast(2f)
                canvas.drawLine(cx - s * 0.75f, cy - s * 0.55f, cx + s * 0.75f, cy - s * 0.55f, strokePaint)
                canvas.drawLine(cx - s * 0.75f, cy, cx + s * 0.75f, cy, strokePaint)
                canvas.drawLine(cx - s * 0.75f, cy + s * 0.55f, cx + s * 0.75f, cy + s * 0.55f, strokePaint)
            }
            GlyphStyle.NINTENDO -> {
                // Crisp plus cross
                strokePaint.strokeWidth = (radius * 0.18f).coerceAtLeast(3f)
                canvas.drawLine(cx - s * 0.75f, cy, cx + s * 0.75f, cy, strokePaint)
                canvas.drawLine(cx, cy - s * 0.75f, cx, cy + s * 0.75f, strokePaint)
            }
            GlyphStyle.MINIMAL_TEXT -> Unit
        }
    }

    private fun drawShareGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int
    ) {
        val s = radius * 0.48f
        strokePaint.color = color
        strokePaint.strokeWidth = (radius * 0.12f).coerceAtLeast(2f)

        // Tray
        path.reset()
        path.moveTo(cx - s * 0.75f, cy + s * 0.18f)
        path.lineTo(cx - s * 0.75f, cy + s * 0.68f)
        path.lineTo(cx + s * 0.75f, cy + s * 0.68f)
        path.lineTo(cx + s * 0.75f, cy + s * 0.18f)
        canvas.drawPath(path, strokePaint)

        // Upward arrow
        canvas.drawLine(cx, cy + s * 0.30f, cx, cy - s * 0.68f, strokePaint)
        path.reset()
        path.moveTo(cx - s * 0.42f, cy - s * 0.28f)
        path.lineTo(cx, cy - s * 0.72f)
        path.lineTo(cx + s * 0.42f, cy - s * 0.28f)
        canvas.drawPath(path, strokePaint)
    }

    private fun drawPlayStationFaceGlyph(
        canvas: Canvas,
        button: GamepadButton,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int
    ) {
        val s = radius * 0.44f
        strokePaint.color = color
        strokePaint.strokeWidth = (radius * 0.13f).coerceAtLeast(2.5f)

        when (button) {
            GamepadButton.SOUTH -> { // Cross
                canvas.drawLine(cx - s, cy - s, cx + s, cy + s, strokePaint)
                canvas.drawLine(cx + s, cy - s, cx - s, cy + s, strokePaint)
            }
            GamepadButton.EAST -> { // Circle
                canvas.drawCircle(cx, cy, s, strokePaint)
            }
            GamepadButton.WEST -> { // Triangle (BTN_Y, Bit 4, physical top)
                path.reset()
                path.moveTo(cx, cy - s * 1.05f)
                path.lineTo(cx + s * 1.02f, cy + s * 0.85f)
                path.lineTo(cx - s * 1.02f, cy + s * 0.85f)
                path.close()
                canvas.drawPath(path, strokePaint)
            }
            GamepadButton.NORTH -> { // Square (BTN_X, Bit 3, physical left)
                rect.set(cx - s * 0.92f, cy - s * 0.92f, cx + s * 0.92f, cy + s * 0.92f)
                canvas.drawRect(rect, strokePaint)
            }
            else -> Unit
        }
    }

    companion object {
        const val WCAG_CONTRAST_LUMINANCE_THRESHOLD = 0.18

        /**
         * Pure WCAG 2.1 relative luminance for 8-bit sRGB channels (JVM-testable without android.graphics.Color).
         */
        fun relativeLuminance(r8: Int, g8: Int, b8: Int): Double {
            val r = r8.coerceIn(0, 255) / 255.0
            val g = g8.coerceIn(0, 255) / 255.0
            val b = b8.coerceIn(0, 255) / 255.0
            val rl = if (r <= 0.03928) r / 12.92 else Math.pow((r + 0.055) / 1.055, 2.4)
            val gl = if (g <= 0.03928) g / 12.92 else Math.pow((g + 0.055) / 1.055, 2.4)
            val bl = if (b <= 0.03928) b / 12.92 else Math.pow((b + 0.055) / 1.055, 2.4)
            return 0.2126 * rl + 0.7152 * gl + 0.0722 * bl
        }

        fun shouldUseDarkText(argb: Int): Boolean {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            return relativeLuminance(r, g, b) > WCAG_CONTRAST_LUMINANCE_THRESHOLD
        }

        /**
         * Returns high-contrast dark or white label color using the 0.18 WCAG relative-luminance threshold.
         */
        fun contrastColorFor(fillArgb: Int): Int {
            return if (shouldUseDarkText(fillArgb)) Color.rgb(18, 18, 22) else Color.WHITE
        }
    }
}
