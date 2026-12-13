package io.github.pilarpaladin.easypad.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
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
    private val brandMatrix = Matrix()
    private val xboxBrandPath: Path by lazy {
        PathParser.createPathFromPathData(XBOX_SIMPLE_ICON_PATH)
    }
    private val psBrandPath: Path by lazy {
        PathParser.createPathFromPathData(PS_SIMPLE_ICON_PATH)
    }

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
            GamepadButton.SHARE -> drawShareGlyph(canvas, glyphStyle, cx, cy, radius, contentColor)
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
                // Authentic Xbox sphere mark (Simple Icons v11, CC0 1.0) scaled from 24x24 viewport
                val scale = (radius * 1.32f) / 24f
                fillPaint.color = if (pressed) contentColor else accentColor
                brandMatrix.reset()
                brandMatrix.setTranslate(-12f, -12f)
                brandMatrix.postScale(scale, scale)
                brandMatrix.postTranslate(cx, cy)
                path.reset()
                xboxBrandPath.transform(brandMatrix, path)
                canvas.drawPath(path, fillPaint)
            }
            GlyphStyle.PLAYSTATION -> {
                // Authentic PlayStation logo mark (Simple Icons, CC0 1.0) scaled from 24x24 viewport
                val scale = (radius * 1.32f) / 24f
                fillPaint.color = contentColor
                brandMatrix.reset()
                brandMatrix.setTranslate(-12f, -12f)
                brandMatrix.postScale(scale, scale)
                brandMatrix.postTranslate(cx, cy)
                path.reset()
                psBrandPath.transform(brandMatrix, path)
                canvas.drawPath(path, fillPaint)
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
        style: GlyphStyle,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int
    ) {
        val s = radius * 0.48f
        strokePaint.color = color
        strokePaint.strokeWidth = (radius * 0.12f).coerceAtLeast(2f)

        when (style) {
            GlyphStyle.NINTENDO -> {
                // Switch Capture icon: rounded square frame + center shutter circle
                rect.set(cx - s * 0.78f, cy - s * 0.78f, cx + s * 0.78f, cy + s * 0.78f)
                canvas.drawRoundRect(rect, s * 0.24f, s * 0.24f, strokePaint)
                fillPaint.color = color
                canvas.drawCircle(cx, cy, s * 0.34f, fillPaint)
            }
            GlyphStyle.XBOX, GlyphStyle.PLAYSTATION -> {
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
            GlyphStyle.MINIMAL_TEXT -> Unit
        }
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

        // Simple Icons v11 Xbox sphere mark (24x24 viewport, CC0 1.0 Universal)
        private const val XBOX_SIMPLE_ICON_PATH =
            "M4.102 21.033C6.211 22.881 8.977 24 12 24c3.026 0 5.789-1.119 7.902-2.967 1.877-1.912-4.316-8.709-7.902-11.417-3.582 2.708-9.779 9.505-7.898 11.417zm11.16-14.406c2.5 2.961 7.484 10.313 6.076 12.912C23.002 17.48 24 14.861 24 12.004c0-3.34-1.365-6.362-3.57-8.536 0 0-.027-.022-.082-.042-.063-.022-.152-.045-.281-.045-.592 0-1.985.434-4.805 3.246zM3.654 3.426c-.057.02-.082.041-.086.042C1.365 5.642 0 8.664 0 12.004c0 2.854.998 5.473 2.661 7.533-1.401-2.605 3.579-9.951 6.08-12.91-2.82-2.813-4.216-3.245-4.806-3.245-.131 0-.223.021-.281.046v-.002zM12 3.551S9.055 1.828 6.755 1.746c-.903-.033-1.454.295-1.521.339C7.379.646 9.659 0 11.984 0H12c2.334 0 4.605.646 6.766 2.085-.068-.046-.615-.372-1.52-.339C14.946 1.828 12 3.545 12 3.545v.006z"

        // Simple Icons PlayStation logo mark (24x24 viewport, CC0 1.0 Universal)
        private const val PS_SIMPLE_ICON_PATH =
            "M8.984 2.596v17.547l3.915 1.261V6.688c0-.69.304-1.151.794-.991.636.18.76.814.76 1.505v5.875c2.441 1.193 4.362-.002 4.362-3.152 0-3.237-1.126-4.675-4.438-5.827-1.307-.448-3.728-1.186-5.39-1.502zm4.656 16.241l6.296-2.275c.715-.258.826-.625.246-.818-.586-.192-1.637-.139-2.357.123l-4.205 1.5V14.98l.24-.085s1.201-.42 2.913-.615c1.696-.18 3.785.03 5.437.661 1.848.601 2.04 1.472 1.576 2.072-.465.6-1.622 1.036-1.622 1.036l-8.544 3.107V18.86zM1.807 18.6c-1.9-.545-2.214-1.668-1.352-2.32.801-.586 2.16-1.052 2.16-1.052l5.615-2.013v2.313L4.205 17c-.705.271-.825.632-.239.826.586.195 1.637.15 2.343-.12L8.247 17v2.074c-.12.03-.256.044-.39.073-1.939.331-3.996.196-6.038-.479z"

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
