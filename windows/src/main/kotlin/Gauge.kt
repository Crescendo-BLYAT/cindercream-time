package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Drawn after a Weston Model 301 round panel meter: brass flange on three screws, a paper scale with its numbers inside
// the arc, a fine looped pointer, and the movement showing round the zero adjuster. All figures are on a 760 square.

private const val CX = 380f
private const val CY = 380f
private const val PX = 380f
private const val PY = 545f
private const val R = 330f
private const val F = 282f
private val Sepia = Color(0xFF1B1007)

private fun angle(p: Float) = (PI * (1.5 + 0.53 * (p - 50) / 100)).toFloat()
private fun degrees(radians: Float) = (radians * 180 / PI).toFloat()
private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b, (a.coerceIn(0f, 1f) * 255).toInt())

/** The same throw of dice every time, so the foxing and scratches stay put. */
private class Dice(private var seed: Long) {
    fun next(): Float { seed = seed * 16807 % 2147483647; return seed / 2147483647f }
}

private fun DrawScope.disc(x: Float, y: Float, r: Float, fill: Color) = drawCircle(fill, r, Offset(x, y))
private fun DrawScope.disc(x: Float, y: Float, r: Float, fill: Brush) = drawCircle(fill, r, Offset(x, y))
private fun DrawScope.glow(x: Float, y: Float, r: Float, vararg stops: Pair<Float, Color>) = Brush.radialGradient(*stops, center = Offset(x, y), radius = r)
private fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Color) = drawLine(color, Offset(x1, y1), Offset(x2, y2), width)

private fun DrawScope.ring(x: Float, y: Float, r: Float, width: Float, color: Color, from: Float = 0f, to: Float = 6.2832f) =
    drawArc(color, degrees(from), degrees(to - from), false, Offset(x - r, y - r), Size(r * 2, r * 2), style = Stroke(width))

private fun DrawScope.screw(x: Float, y: Float, r: Float, turn: Float) {
    disc(x, y, r + 4, Color(0xFF040202))
    disc(x, y, r, glow(x - r * 0.4f, y - r * 0.4f, r * 1.6f, 0f to Color(0xFFFFF0BC), 0.45f to Color(0xFFB9883A), 1f to Color(0xFF3A2306)))
    line(x - cos(turn) * r * 0.82f, y - sin(turn) * r * 0.82f, x + cos(turn) * r * 0.82f, y + sin(turn) * r * 0.82f, r * 0.3f, Color(0xFF171107))
}

/** A disc of turned brass: bands of light and shade running round it. */
private fun DrawScope.turned(r: Float, shift: Float) {
    val centre = Offset(CX, CY)
    val bands = Brush.sweepGradient(
        0f to Color(0xFF7A5418), 0.09f to Color(0xFFF7DC93), 0.19f to Color(0xFFA8782A), 0.33f to Color(0xFF4E3209), 0.47f to Color(0xFFC99A45),
        0.6f to Color(0xFFFFE9AC), 0.72f to Color(0xFF8C601E), 0.86f to Color(0xFF3F2807), 1f to Color(0xFF7A5418), center = centre,
    )
    rotate(degrees(shift), centre) { drawCircle(bands, r, centre) }
}

private fun circle(x: Float, y: Float, r: Float) = Path().apply { addOval(Rect(Offset(x, y), r)) }

/**
 * The download gauge. [at] is where the needle points, in per cent; it may sway a little past the figure.
 * [now] is in seconds and only makes the lamp flicker.
 */
@Composable
fun BrassGauge(at: Float, now: Float, part: Float, modifier: Modifier) {
    val measure = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = "Download progress, ${(part * 100).toInt()} percent" }) {
        val k = size.minDimension / 760f
        val warm = 0.66f + 0.34f * (at / 100f).coerceIn(0f, 1f)
        val flick = 1f + 0.022f * sin(now * 9.1f) + 0.015f * sin(now * 23.7f)
        scale(k, k, Offset.Zero) {
            // the lamp's light spilling round the case
            disc(CX, CY, 420f, glow(CX, CY, 420f, 0.86f to rgba(255, 126, 18, 0.5f * warm * flick), 1f to Color.Transparent))
            fun words(text: String, x: Float, y: Float, px: Float, family: FontFamily, weight: FontWeight, gap: Float = 0f) {
                val laid = measure.measure(text, TextStyle(color = Sepia, fontFamily = family, fontWeight = weight, fontSize = px.toSp(), letterSpacing = gap.toSp()), softWrap = false)
                drawText(laid, topLeft = Offset(x - laid.size.width / 2f, y - laid.size.height / 2f))
            }
            // cast brass flange, knurled rim, rivets and a turned bezel
            turned(372f, 2.2f)
            for (i in 0 until 180) {
                val a = (i * PI / 90).toFloat()
                line(CX + cos(a) * 362, CY + sin(a) * 362, CX + cos(a) * 372, CY + sin(a) * 372, 3f, if (i % 2 == 1) rgba(40, 22, 0, 0.6f) else rgba(255, 238, 180, 0.35f))
            }
            ring(CX, CY, 361f, 3f, rgba(46, 26, 2, 0.8f))
            turned(338f, 5.1f); ring(CX, CY, 338f, 3f, rgba(255, 238, 184, 0.8f), 3.3f, 5.4f); ring(CX, CY, 340f, 3f, rgba(40, 22, 0, 0.75f), 0.2f, 2.4f)
            turned(317f, 0.9f); ring(CX, CY, 317f, 3f, rgba(40, 22, 0, 0.8f), 3.3f, 5.6f); ring(CX, CY, 316f, 2f, rgba(255, 238, 184, 0.7f), 0.3f, 2.2f)
            disc(CX, CY, 300f, Color(0xFF1C1004)); ring(CX, CY, 296f, 7f, Color(0xFF5D3D0E)); ring(CX, CY, 293f, 2f, rgba(255, 230, 160, 0.5f), 0.2f, 2.6f)
            for (i in 0 until 24) {
                val a = (i * PI / 12 + 0.13).toFloat()
                val x = CX + cos(a) * 327.5f
                val y = CY + sin(a) * 327.5f
                disc(x + 1, y + 2, 6.5f, rgba(30, 16, 0, 0.6f))
                disc(x, y, 6f, glow(x - 2, y - 2, 9f, 0f to Color(0xFFFFF2C4), 0.5f to Color(0xFFB5842F), 1f to Color(0xFF452A05)))
            }
            for ((a, turn) in listOf(-PI / 2 to 0.4f, PI * 0.833 to -0.8f, PI * 0.167 to 1.2f)) screw(CX + cos(a).toFloat() * 350, CY + sin(a).toFloat() * 350, 12f, turn)

            // the paper face, lit from behind
            clipPath(circle(CX, CY, F + 8)) {
                disc(CX, CY, F + 8, Color(0xFFC9A066))
                disc(CX, CY, F + 8, glow(CX, 592f, 430f, 0f to rgba(255, 216, 110, warm * flick), 0.2f to rgba(255, 160, 32, 0.9f * warm * flick), 0.5f to rgba(214, 112, 22, 0.55f * warm), 1f to rgba(70, 34, 6, 0.1f)))
                disc(CX, CY, F + 8, glow(CX, 540f, 440f, 0f to Color.Transparent, 0.55f to rgba(60, 26, 2, 0.08f), 0.82f to rgba(58, 24, 0, 0.42f), 1f to rgba(22, 8, 0, 0.82f)))
                val dice = Dice(7)
                repeat(1100) {
                    val x = CX - F + dice.next() * 2 * F
                    val y = CY - F + dice.next() * 2 * F
                    val r = 0.4f + dice.next() * dice.next() * dice.next() * 5
                    disc(x, y, r, rgba(92, 48, 10, 0.03f + 0.11f * dice.next()))
                }
                fun point(p: Float, r: Float) = Offset(PX + cos(angle(p)) * r, PY + sin(angle(p)) * r)
                listOf(0xFF8E1C14, 0xFFBD5A14, 0xFFD9971C, 0xFFC9B832, 0xFF4F7D24).forEachIndexed { i, c -> ring(PX, PY, R - 21, 40f, Color(c), angle(i * 20f), angle(i * 20f + 20)) }
                ring(PX, PY, R - 9, 14f, rgba(255, 244, 200, 0.16f), angle(0f), angle(100f))
                repeat(260) {
                    val p = dice.next() * 100
                    val spot = point(p, R - 40 + dice.next() * 38)
                    val r = 0.6f + dice.next() * dice.next() * 3
                    disc(spot.x, spot.y, r, rgba(238, 208, 150, 0.1f + 0.25f * dice.next()))
                }
                for (p in 0..100 step 20) drawLine(Sepia, point(p.toFloat(), R - 42), point(p.toFloat(), R + 9), 3f)
                ring(PX, PY, R, 2.2f, Sepia, angle(0f), angle(100f))
                ring(PX, PY, R - 42, 1.4f, rgba(27, 16, 7, 0.7f), angle(0f), angle(100f))
                for (p in 2 until 100 step 2) drawLine(Sepia, point(p.toFloat(), R), point(p.toFloat(), R + if (p % 10 == 0) 11 else 7), if (p % 10 == 0) 2.6f else 1.3f)
                for (p in 0..100 step 20) {
                    val spot = point(p.toFloat(), R + 27)
                    rotate(degrees(angle(p.toFloat())) + 90, spot) { words("$p", spot.x, spot.y, 30f, FontFamily.Serif, FontWeight.Bold) }
                }
                words("PER CENT  POURED", CX, 346f, 25f, FontFamily.SansSerif, FontWeight.SemiBold, 4f)
                words("CINDER & CREAM INSTRUMENT CO., BREWTOWN, U.S.A.", CX, 400f, 14f, FontFamily.SansSerif, FontWeight.SemiBold, 0.4f)
                words("MODEL 301", 206f, 505f, 17f, FontFamily.SansSerif, FontWeight.SemiBold, 1f)
                words("NO. 1927", 556f, 505f, 17f, FontFamily.SansSerif, FontWeight.SemiBold, 1f)
                screw(137f, 432f, 9f, 0.3f); screw(623f, 432f, 9f, -1.1f)
                // the movement, seen round the adjuster: bracket, jewel screws and hairspring
                drawPath(Path().apply { moveTo(280f, 665f); lineTo(292f, 535f); cubicTo(305f, 470f, 455f, 470f, 468f, 535f); lineTo(480f, 665f); close() }, Color(0xFF120C08))
                drawPath(
                    Path().apply {
                        moveTo(300f, 665f); lineTo(308f, 540f); lineTo(350f, 528f); lineTo(358f, 575f); lineTo(402f, 575f); lineTo(410f, 528f); lineTo(452f, 540f); lineTo(460f, 665f); close()
                    },
                    Brush.linearGradient(0f to Color(0xFFE9E2D0), 0.45f to Color(0xFF8F887A), 1f to Color(0xFFC6BEAC), start = Offset(300f, 500f), end = Offset(460f, 640f)),
                )
                var coil = 7f
                while (coil <= 29f) { ring(PX, PY, coil, 1.1f, rgba(196, 132, 62, 0.95f), coil, coil + 5.6f); coil += 3.4f }
                screw(318f, 558f, 8f, 1f); screw(442f, 558f, 8f, -0.3f)
                hand(at, 9f, 13f, true)
                hand(at, 0f, 0f, false)
                disc(PX, PY, 10f, glow(PX - 4, PY - 4, 14f, 0f to Color(0xFFD8D0BD), 1f to Color(0xFF3A3326)))
            }
            // worn glass: clouded patches, rubbing in every direction and a few deeper scratches
            clipPath(circle(CX, CY, F + 8)) {
                val dice = Dice(41)
                fun spot() = Offset(CX - F + dice.next() * 2 * F, CY - F + dice.next() * 2 * F)
                repeat(16) {
                    val p = spot()
                    val r = 30 + dice.next() * 110
                    disc(p.x, p.y, r, glow(p.x, p.y, r, 0f to rgba(255, 244, 220, 0.04f + dice.next() * 0.07f), 1f to Color.Transparent))
                }
                repeat(320) {
                    val p = spot()
                    val a = dice.next() * 6.283f
                    val n = 4 + dice.next() * 20
                    line(p.x, p.y, p.x + cos(a) * n, p.y + sin(a) * n, 1f, rgba(255, 244, 220, 0.06f + dice.next() * 0.14f))
                }
                for (i in 0 until 12) {
                    val p = spot()
                    val a = -0.85f + dice.next() * 0.6f + if (i % 4 == 3) 1.7f else 0f
                    val n = 55 + dice.next() * 150
                    val x1 = p.x + cos(a) * n
                    val y1 = p.y + sin(a) * n
                    val bend = (dice.next() - 0.5f) * n * 0.14f
                    val mx = (p.x + x1) / 2 - sin(a) * bend
                    val my = (p.y + y1) / 2 + cos(a) * bend
                    val lit = 0.18f + dice.next() * 0.32f
                    val path = Path().apply { moveTo(p.x, p.y); quadraticTo(mx, my, x1, y1) }
                    translate(1f, 2f) { drawPath(path, rgba(32, 14, 0, lit * 0.55f), style = Stroke(1.6f)) }
                    drawPath(path, Brush.linearGradient(0f to Color.Transparent, 0.5f to rgba(255, 244, 220, lit), 1f to Color.Transparent, start = p, end = Offset(x1, y1)), style = Stroke(1.8f))
                }
            }
            // the case's lobe holding the zero adjuster
            val lobe = Path().apply {
                moveTo(235f, 662f); cubicTo(300f, 652f, 306f, 590f, 380f, 590f); cubicTo(454f, 590f, 460f, 652f, 525f, 662f)
                arcTo(Rect(Offset(CX, CY), 318f), degrees(1.11f), degrees(0.92f), false)
                close()
            }
            drawPath(lobe, Brush.linearGradient(0f to Color(0xFF6D4A14), 0.3f to Color(0xFFE6C174), 0.55f to Color(0xFF9A6C22), 1f to Color(0xFF4A2F08), start = Offset(240f, 590f), end = Offset(520f, 700f)))
            drawPath(lobe, rgba(52, 30, 2, 0.85f), style = Stroke(2f))
            disc(380f, 643f, 33f, Color(0xFF2A1903))
            disc(380f, 643f, 28f, glow(368f, 630f, 40f, 0f to Color(0xFFFFEFBD), 0.55f to Color(0xFFB3822F), 1f to Color(0xFF4A2E07)))
            line(362f, 652f, 398f, 634f, 7f, Color(0xFF2A1903))
            // old glass: the window catches the light in one broad sweep
            clipPath(circle(CX, CY, F + 8)) {
                disc(CX, CY, F + 8, glow(CX, CY, F + 8, 0.72f to Color.Transparent, 1f to rgba(40, 14, 0, 0.55f)))
                ring(CX, CY, F - 24, 30f, rgba(255, 255, 255, 0.085f), 3.45f, 4.55f)
                ring(CX, CY, F - 52, 10f, rgba(255, 255, 255, 0.07f), 3.65f, 4.2f)
                ring(CX, CY, F - 20, 14f, rgba(255, 255, 255, 0.05f), 0.55f, 1.05f)
            }
            ring(CX, CY, F + 8, 3f, rgba(255, 214, 160, 0.28f))
        }
    }
}

/** The hand of an old compound gauge: a ring near the point, a crescent tail, red enamel. */
private fun DrawScope.hand(at: Float, dx: Float, dy: Float, shadow: Boolean) {
    val h = 7.5f
    val length = R - 6
    val eye = h * 2.3f
    val e = length * 0.68f
    val tail = 40f
    val body = Path().apply {
        moveTo(-tail + 10, -h * 0.6f); lineTo(0f, -h); lineTo(e - eye, -h * 0.38f); lineTo(e - eye, h * 0.38f); lineTo(0f, h); lineTo(-tail + 10, h * 0.6f); close()
        moveTo(e + eye, -h * 0.46f); lineTo(length, 0f); lineTo(e + eye, h * 0.46f); close()
    }
    val loop = Path().apply {
        fillType = PathFillType.EvenOdd
        addOval(Rect(Offset(e, 0f), eye * 1.12f)); addOval(Rect(Offset(e, 0f), eye * 0.6f))
    }
    val moon = Path().apply {
        arcTo(Rect(Offset(-tail, 0f), h * 2.4f), degrees(0.62f), degrees(6.2832f - 1.24f), true)
        arcTo(Rect(Offset(-tail - h * 1.35f, 0f), h * 1.95f), degrees(-0.82f), degrees(1.64f), false)
        close()
    }
    translate(PX + dx, PY + dy) {
        rotate(degrees(angle(at)), Offset.Zero) {
            val enamel = if (shadow) Brush.verticalGradient(listOf(rgba(40, 14, 0, 0.34f), rgba(40, 14, 0, 0.34f)))
            else Brush.verticalGradient(0f to Color(0xFFEE5A40), 0.5f to Color(0xFFB31C0B), 1f to Color(0xFF660A03), startY = -h * 2.4f, endY = h * 2.4f)
            for (p in listOf(body, loop, moon)) drawPath(p, enamel)
            if (!shadow) {
                for (p in listOf(body, loop, moon)) drawPath(p, Color(0xFF360502), style = Stroke(1.2f))
                line(14f, -h * 0.3f, e - eye - 10, -h * 0.14f, 1.8f, rgba(255, 200, 170, 0.6f))
            }
        }
    }
}
