package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// The materials the radio is built from.

val Espresso = Color(0xFF140C07)
val Brass = Color(0xFFC89B54)
val BrassLight = Color(0xFFF2D79B)
val BrassDark = Color(0xFF5C3F16)
val Cream = Color(0xFFEFE2C4)
val Ink = Color(0xFF2E1C0E)
val Amber = Color(0xFFFF9E3D)
val Oxblood = Color(0xFF8E2F22)

val BrassFill = Brush.linearGradient(listOf(BrassLight, Brass, BrassDark, Brass, BrassLight, BrassDark))

fun DrawScope.rounded(brush: Brush, r: Float, at: Offset = Offset.Zero, s: Size = size) = drawRoundRect(brush, at, s, CornerRadius(r))

fun DrawScope.screw(c: Offset, r: Float, turn: Float) {
    drawCircle(Color.Black.copy(alpha = 0.6f), r * 1.25f, c + Offset(0f, r * 0.2f))
    drawCircle(Brush.radialGradient(listOf(BrassLight, BrassDark), c - Offset(r * 0.3f, r * 0.3f), r * 1.5f), r, c)
    rotate(turn, c) { drawLine(Ink, c - Offset(r * 0.7f, 0f), c + Offset(r * 0.7f, 0f), r * 0.24f, StrokeCap.Round) }
}

/** A brass flourish for the corner at [c]; [dx]/[dy] point into the panel. */
fun DrawScope.flourish(c: Offset, dx: Float, dy: Float, s: Float) {
    fun p(x: Float, y: Float) = Offset(c.x + dx * x * s, c.y + dy * y * s)
    val path = Path().apply {
        fun m(a: Offset) = moveTo(a.x, a.y)
        fun q(a: Offset, b: Offset, d: Offset) = cubicTo(a.x, a.y, b.x, b.y, d.x, d.y)
        m(p(0.1f, 1f)); q(p(0.1f, 0.45f), p(0.45f, 0.1f), p(1f, 0.1f))
        m(p(0.1f, 0.62f)); q(p(0.36f, 0.62f), p(0.45f, 0.36f), p(0.3f, 0.3f)); q(p(0.18f, 0.27f), p(0.16f, 0.45f), p(0.28f, 0.44f))
        m(p(0.62f, 0.1f)); q(p(0.62f, 0.36f), p(0.36f, 0.45f), p(0.3f, 0.3f))
    }
    drawPath(path, Brass.copy(alpha = 0.85f), style = Stroke(s * 0.045f, cap = StrokeCap.Round))
    drawCircle(BrassLight, s * 0.05f, p(1f, 0.1f))
    drawCircle(BrassLight, s * 0.05f, p(0.1f, 1f))
}

/** Walnut with a grain that is the same every time it is drawn. */
fun DrawScope.walnut(seed: Int, base: Color = Color(0xFF3A2113)) {
    drawRect(Brush.verticalGradient(listOf(base, Color(0xFF241308), base, Color(0xFF1B0E06))))
    val r = Random(seed)
    val step = 5.dp.toPx()
    var y = 0f
    while (y < size.height) {
        val path = Path().apply {
            moveTo(0f, y)
            val wave = r.nextFloat() * step * 3
            cubicTo(size.width * 0.3f, y - wave, size.width * 0.65f, y + wave, size.width, y + (r.nextFloat() - 0.5f) * step * 4)
        }
        val light = r.nextFloat() > 0.6f
        drawPath(path, if (light) Color(0xFF8A5A2E).copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.28f), style = Stroke(r.nextFloat() * step * 0.7f + 1f))
        y += step * (0.6f + r.nextFloat())
    }
}

/** A raised walnut bay with a brass bead, screws and corner flourishes. */
fun Modifier.bay(seed: Int, ornate: Boolean = true): Modifier = drawWithCache {
    val r = 14.dp.toPx()
    val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
    onDrawBehind {
        drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(0f, 4.dp.toPx()), size, CornerRadius(r))
        clipPath(clip) {
            walnut(seed, Color(0xFF2E1A0E))
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center, size.maxDimension * 0.72f))
        }
        drawRoundRect(BrassFill, cornerRadius = CornerRadius(r), style = Stroke(2.5.dp.toPx()))
        val i = 5.dp.toPx()
        drawRoundRect(Brass.copy(alpha = 0.35f), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(r - i / 2), Stroke(1.dp.toPx()))
        if (ornate) {
            val s = minOf(22.dp.toPx(), size.minDimension * 0.24f)
            val m = 6.dp.toPx()
            flourish(Offset(m, m), 1f, 1f, s); flourish(Offset(size.width - m, m), -1f, 1f, s)
            flourish(Offset(m, size.height - m), 1f, -1f, s); flourish(Offset(size.width - m, size.height - m), -1f, -1f, s)
        }
    }
}

/** An engraved brass label. */
@Composable
fun Engraved(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = BrassLight, italic: Boolean = false) {
    BasicText(
        text, modifier, maxLines = 1, softWrap = false,
        style = TextStyle(
            color = color, textAlign = TextAlign.Center, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
            letterSpacing = if (italic) 0.sp else 1.5.sp, shadow = Shadow(Color.Black, Offset(0f, 2f), 2f),
        ),
        autoSize = TextAutoSize.StepBased(6.sp, size, 0.5.sp),
    )
}

/** A bakelite knob with a brass cap. Drag up or right to turn it up. */
@Composable
fun Knob(label: String, value: Float, onTurn: (Float) -> Unit, onDetent: () -> Unit, modifier: Modifier = Modifier) {
    val now by rememberUpdatedState(value)
    val turn by rememberUpdatedState(onTurn)
    val click by rememberUpdatedState(onDetent)
    Column(
        modifier.semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
            setProgress { turn(it.coerceIn(0f, 1f)); true }
        },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                var v = 0f
                detectDragGestures(onDragStart = { v = now }) { change, d ->
                    change.consume()
                    val before = (v * 20).toInt()
                    v = (v + (d.x - d.y) / 160.dp.toPx()).coerceIn(0f, 1f)
                    if ((v * 20).toInt() != before) click()
                    turn(v)
                }
            },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val c = center
                for (i in 0..10) {
                    val a = (135 + i * 27) * PI / 180
                    val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                    drawLine(if (i / 10f <= value + 0.001f) Amber else Brass.copy(alpha = 0.4f), c + d * (r * 0.86f), c + d * (r * 0.98f), r * 0.05f, StrokeCap.Round)
                }
                drawCircle(Color.Black.copy(alpha = 0.6f), r * 0.76f, c + Offset(0f, r * 0.1f))
                drawCircle(Brush.radialGradient(listOf(Color(0xFF4A3527), Color(0xFF0F0906)), c - Offset(r * 0.25f, r * 0.3f), r), r * 0.74f, c)
                for (i in 0 until 28) rotate(i * 360f / 28 + value * 270f, c) {
                    drawLine(Color.Black.copy(alpha = 0.7f), c - Offset(0f, r * 0.73f), c - Offset(0f, r * 0.6f), r * 0.05f)
                }
                drawCircle(Brush.linearGradient(listOf(BrassLight, BrassDark, Brass), c - Offset(r * 0.45f, r * 0.45f), c + Offset(r * 0.45f, r * 0.45f)), r * 0.46f, c)
                rotate(-135f + value * 270f, c) { drawLine(Ink, c - Offset(0f, r * 0.42f), c - Offset(0f, r * 0.14f), r * 0.09f, StrokeCap.Round) }
            }
        }
        Engraved(label, 11.sp, Modifier.fillMaxWidth())
    }
}

/** A glass valve on its brass socket. [glow] 0..1 is how hot it is. */
fun DrawScope.valveTube(area: Rect, glow: Float) {
    val w = area.width; val h = area.height
    val cx = area.center.x
    val glassTop = area.top + h * 0.06f
    val baseTop = area.top + h * 0.82f
    val hot = Color(0xFFFF7A1A)

    drawCircle(Brush.radialGradient(listOf(hot.copy(alpha = 0.12f + 0.38f * glow), Color.Transparent), Offset(cx, area.top + h * 0.5f), w * 0.95f), w * 0.95f, Offset(cx, area.top + h * 0.5f))

    val glass = Path().apply {
        moveTo(cx - w * 0.34f, baseTop)
        lineTo(cx - w * 0.34f, glassTop + w * 0.3f)
        cubicTo(cx - w * 0.34f, glassTop + w * 0.04f, cx - w * 0.14f, glassTop, cx - w * 0.04f, glassTop)
        lineTo(cx, area.top)
        lineTo(cx + w * 0.04f, glassTop)
        cubicTo(cx + w * 0.14f, glassTop, cx + w * 0.34f, glassTop + w * 0.04f, cx + w * 0.34f, glassTop + w * 0.3f)
        lineTo(cx + w * 0.34f, baseTop)
        close()
    }
    drawPath(glass, Brush.horizontalGradient(listOf(Color(0x40BFD8E8), Color(0x12000000), Color(0x30FFFFFF)), cx - w * 0.34f, cx + w * 0.34f))
    clipPath(glass) {
        // getter flash at the top, plates, then the filament that carries the glow
        drawRect(Brush.verticalGradient(listOf(Color(0xB0A9A9B4), Color.Transparent), glassTop, glassTop + h * 0.16f), Offset(cx - w / 2, area.top), Size(w, h * 0.22f))
        val plateTop = area.top + h * 0.3f; val plateH = h * 0.4f
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF26201D), Color(0xFF6A5C52), Color(0xFF1D1816)), cx - w * 0.2f, cx + w * 0.2f), Offset(cx - w * 0.2f, plateTop), Size(w * 0.4f, plateH), CornerRadius(w * 0.06f))
        for (i in 1..4) drawLine(Color.Black.copy(alpha = 0.55f), Offset(cx - w * 0.2f, plateTop + plateH * i / 5), Offset(cx + w * 0.2f, plateTop + plateH * i / 5), 1.5f)
        drawRect(Color(0xFF9A8B7C), Offset(cx - w * 0.25f, plateTop - h * 0.03f), Size(w * 0.5f, h * 0.015f))
        val core = Offset(cx, plateTop + plateH * 0.55f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0C0).copy(alpha = 0.35f + 0.65f * glow), hot.copy(alpha = 0.3f + 0.6f * glow), Color.Transparent), core, w * (0.26f + 0.16f * glow)), w * (0.26f + 0.16f * glow), core)
        val filament = Path().apply {
            var x = cx - w * 0.1f
            moveTo(x, baseTop)
            lineTo(x, plateTop + plateH * 0.25f)
            var up = false
            while (x < cx + w * 0.09f) { x += w * 0.05f; lineTo(x, plateTop + plateH * if (up) 0.25f else 0.12f); up = !up }
            lineTo(x, baseTop)
        }
        drawPath(filament, Color(0xFFFFD89A).copy(alpha = 0.55f + 0.45f * glow), style = Stroke(w * (0.015f + 0.012f * glow), cap = StrokeCap.Round))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, hot.copy(alpha = 0.25f + 0.45f * glow)), baseTop - h * 0.14f, baseTop), Offset(cx - w / 2, baseTop - h * 0.14f), Size(w, h * 0.14f))
    }
    drawPath(glass, Color(0x80FFF3E0), style = Stroke(1.2.dp.toPx()))
    drawLine(Color.White.copy(alpha = 0.5f), Offset(cx - w * 0.25f, glassTop + w * 0.32f), Offset(cx - w * 0.25f, baseTop - h * 0.1f), w * 0.035f, StrokeCap.Round)
    drawRoundRect(BrassFill, Offset(cx - w * 0.4f, baseTop), Size(w * 0.8f, h * 0.1f), CornerRadius(w * 0.05f))
    drawRoundRect(Color(0xFF120C09), Offset(cx - w * 0.32f, baseTop + h * 0.1f), Size(w * 0.64f, h * 0.08f), CornerRadius(w * 0.04f))
}

/** A tape reel. [tape] 0..1 is how much is wound on it, [turn] its angle. */
fun DrawScope.reel(c: Offset, r: Float, tape: Float, turn: Float) {
    drawCircle(Color.Black.copy(alpha = 0.5f), r * 1.02f, c + Offset(0f, r * 0.08f))
    drawCircle(Color(0xFF2A1A10), r, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF6B4226), Color(0xFF3B2312)), c, r), r * (0.38f + 0.56f * tape), c)
    drawCircle(Brass, r, c, style = Stroke(r * 0.07f))
    rotate(turn, c) {
        for (i in 0 until 3) rotate(i * 120f, c) { drawLine(BrassLight, c, c - Offset(0f, r * 0.93f), r * 0.14f) }
    }
    drawCircle(Brush.radialGradient(listOf(BrassLight, BrassDark), c - Offset(r * 0.1f, r * 0.1f), r * 0.45f), r * 0.3f, c)
    drawCircle(Ink, r * 0.08f, c)
}
