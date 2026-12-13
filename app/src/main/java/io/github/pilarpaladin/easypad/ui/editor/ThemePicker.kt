package io.github.pilarpaladin.easypad.ui.editor

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GlyphStyle
import io.github.pilarpaladin.easypad.model.LayoutTheme
import io.github.pilarpaladin.easypad.model.RenderMode
import io.github.pilarpaladin.easypad.ui.SettingToggleRow

enum class ColorSlot(val label: String) { REST("Resting"), PRESSED("Pressed"), STROKE("Border") }

@Composable
fun AppearanceEditorPage(
    layout: GamepadLayout,
    onLayoutUpdated: (GamepadLayout) -> Unit
) {
    var activeSlot by remember { mutableStateOf(ColorSlot.PRESSED) }

    val activeArgb = when (activeSlot) {
        ColorSlot.REST -> layout.theme.restFillArgb
        ColorSlot.PRESSED -> layout.theme.pressedFillArgb
        ColorSlot.STROKE -> layout.theme.strokeArgb
    }

    // Preserve hue state independently when dragging through black/white/gray
    val initialHsv = remember(activeSlot) {
        FloatArray(3).also { AndroidColor.colorToHSV(activeArgb, it) }
    }
    var hue by remember(activeSlot) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(activeSlot) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(activeSlot) { mutableFloatStateOf(initialHsv[2]) }

    fun emitColor(h: Float, s: Float, v: Float) {
        val argb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        val newTheme = when (activeSlot) {
            ColorSlot.REST -> layout.theme.copy(restFillArgb = argb)
            ColorSlot.PRESSED -> layout.theme.copy(pressedFillArgb = argb)
            ColorSlot.STROKE -> layout.theme.copy(strokeArgb = argb)
        }
        onLayoutUpdated(layout.copy(theme = newTheme, savedCustomTheme = newTheme))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Hybrid Styling: Authentic Console Art vs Themed Shapes/Glyphs (remembers last custom colors)
        Text("Visual Mode", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
                RenderMode.CONSOLE_ART to "Console Art",
                RenderMode.THEMED_SHAPES to "Themed Shapes"
            )
            modes.forEach { (mode, label) ->
                val selected = layout.renderMode == mode
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                        .clickable {
                            if (mode == RenderMode.CONSOLE_ART && layout.renderMode != RenderMode.CONSOLE_ART) {
                                // Remember custom colors before entering Console Art mode
                                val targetPack = if (layout.effectiveArtPack() == ConsoleArtPack.NONE) {
                                    ConsoleArtPack.XBOX
                                } else {
                                    layout.effectiveArtPack()
                                }
                                onLayoutUpdated(
                                    layout.copy(
                                        renderMode = RenderMode.CONSOLE_ART,
                                        artPack = targetPack,
                                        savedCustomTheme = layout.savedCustomTheme ?: layout.theme
                                    )
                                )
                            } else if (mode == RenderMode.THEMED_SHAPES && layout.renderMode != RenderMode.THEMED_SHAPES) {
                                // Restore last remembered custom colors when returning to Themed Shapes
                                val restored = layout.savedCustomTheme ?: layout.theme
                                onLayoutUpdated(
                                    layout.copy(
                                        renderMode = RenderMode.THEMED_SHAPES,
                                        theme = restored
                                    )
                                )
                            }
                        }
                        .padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color(0xFF8AB4F8) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        // Console Art Pack selector when in Console Art mode
        if (layout.renderMode == RenderMode.CONSOLE_ART) {
            Text("Console Art Pack", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            val packRows = listOf(
                listOf(
                    ConsoleArtPack.XBOX to "Xbox",
                    ConsoleArtPack.PLAYSTATION to "PS5",
                    ConsoleArtPack.SWITCH to "Switch",
                    ConsoleArtPack.SWITCH_2 to "Switch 2"
                ),
                listOf(
                    ConsoleArtPack.STEAM_DECK to "Deck",
                    ConsoleArtPack.WII_U to "Wii U",
                    ConsoleArtPack.GAMECUBE to "GC"
                )
            )
            packRows.forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    rowItems.forEach { (pack, label) ->
                        val selected = layout.effectiveArtPack() == pack
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                                .clickable {
                                    val matchingGlyph = when (pack) {
                                        ConsoleArtPack.XBOX, ConsoleArtPack.STEAM_DECK -> GlyphStyle.XBOX
                                        ConsoleArtPack.PLAYSTATION -> GlyphStyle.PLAYSTATION
                                        ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2,
                                        ConsoleArtPack.WII_U, ConsoleArtPack.GAMECUBE -> GlyphStyle.NINTENDO
                                        ConsoleArtPack.NONE -> GlyphStyle.MINIMAL_TEXT
                                    }
                                    onLayoutUpdated(layout.copy(artPack = pack, glyphStyle = matchingGlyph))
                                }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color(0xFF8AB4F8) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        SettingToggleRow(
            title = "Iconic Face Colors",
            subtitle = "Keep Xbox/PS button accents across themes",
            checked = layout.useIconicFaceColors,
            enabled = true,
            onCheckedChange = { onLayoutUpdated(layout.copy(useIconicFaceColors = it)) }
        )

        // Glyph style selector
        Text("Logo & Glyph Style", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            val labels = listOf(
                GlyphStyle.XBOX to "Xbox",
                GlyphStyle.PLAYSTATION to "PS",
                GlyphStyle.NINTENDO to "Nintendo",
                GlyphStyle.MINIMAL_TEXT to "Text"
            )
            labels.forEach { (style, text) ->
                val selected = layout.glyphStyle == style
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                        .clickable { onLayoutUpdated(layout.copy(glyphStyle = style)) }
                        .padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = text,
                        color = if (selected) Color(0xFF8AB4F8) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        // Stepped whole-pad opacity (6 steps down to 25% floor, never 0%)
        Text("Pad Opacity (${(layout.clampedOpacity() * 100).toInt()}%)", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            GamepadLayout.OPACITY_STEPS.forEach { step ->
                val selected = kotlin.math.abs(layout.clampedOpacity() - step) < 0.03f
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                        .clickable { onLayoutUpdated(layout.copy(opacity = step)) }
                        .padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${(step * 100).toInt()}%",
                        color = if (selected) Color(0xFF8AB4F8) else Color.White,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Curated preset themes (swatched by pressed accent color, applied live)
        Text("Preset Themes", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            LayoutTheme.PRESETS.forEach { (_, presetTheme) ->
                val selected = layout.theme == presetTheme
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(presetTheme.pressedFillArgb))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Color.White else Color(0xFF555B6E),
                            shape = CircleShape
                        )
                        .clickable {
                            onLayoutUpdated(layout.copy(theme = presetTheme))
                            val hsv = FloatArray(3)
                            val target = when (activeSlot) {
                                ColorSlot.REST -> presetTheme.restFillArgb
                                ColorSlot.PRESSED -> presetTheme.pressedFillArgb
                                ColorSlot.STROKE -> presetTheme.strokeArgb
                            }
                            AndroidColor.colorToHSV(target, hsv)
                            hue = hsv[0]
                            sat = hsv[1]
                            value = hsv[2]
                        }
                )
            }
        }

        // Custom HSV color picker
        Text("Custom Colors", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            ColorSlot.entries.forEach { slot ->
                val selected = activeSlot == slot
                val swatchArgb = when (slot) {
                    ColorSlot.REST -> layout.theme.restFillArgb
                    ColorSlot.PRESSED -> layout.theme.pressedFillArgb
                    ColorSlot.STROKE -> layout.theme.strokeArgb
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                        .clickable { activeSlot = slot }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(swatchArgb))
                            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    )
                    Text(slot.label, color = Color.White, fontSize = 11.sp)
                }
            }
        }

        // Saturation / Value square (preserves hue even at pure black/white/gray)
        val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color(0xFF454A59), RoundedCornerShape(8.dp))
                .pointerInput(activeSlot, hue) {
                    detectTapGestures { offset ->
                        val s = (offset.x / size.width).coerceIn(0f, 1f)
                        val v = (1f - offset.y / size.height).coerceIn(0f, 1f)
                        sat = s
                        value = v
                        emitColor(hue, s, v)
                    }
                }
                .pointerInput(activeSlot, hue) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val s = (change.position.x / size.width).coerceIn(0f, 1f)
                        val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        sat = s
                        value = v
                        emitColor(hue, s, v)
                    }
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val cx = sat * size.width
            val cy = (1f - value) * size.height
            drawCircle(color = Color.White, radius = 7.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
            drawCircle(color = Color.Black, radius = 5.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
        }

        // Hue slider
        val rainbow = remember {
            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .border(1.dp, Color(0xFF454A59), RoundedCornerShape(11.dp))
                .pointerInput(activeSlot, sat, value) {
                    detectTapGestures { offset ->
                        val h = ((offset.x / size.width).coerceIn(0f, 1f)) * 360f
                        hue = h
                        emitColor(h, sat, value)
                    }
                }
                .pointerInput(activeSlot, sat, value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val h = ((change.position.x / size.width).coerceIn(0f, 1f)) * 360f
                        hue = h
                        emitColor(h, sat, value)
                    }
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(rainbow))
            val hx = (hue / 360f) * size.width
            drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(hx, size.height * 0.5f), style = Stroke(2.5.dp.toPx()))
        }
    }
}
