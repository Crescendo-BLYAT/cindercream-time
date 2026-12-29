package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// The first-time overlay: the radio dims except its dial and its flask, and a card says what they are for.

private val Gold = Color(0xFFFFC766)
private val Gilt = Brush.linearGradient(listOf(Color(0xFFFFF3C1), Color(0xFFBF9852), Color(0xFF72542B), Color(0xFFDBB977), Color(0xFF634723)))
private val Milk = Color(0xFFF6E7C8)

/** An arrow along [path], its head at [tip] with barbs towards [a] and [b]. */
private fun DrawScope.arrow(path: Path, tip: Offset, a: Offset, b: Offset, thick: Float) {
    val pen = Stroke(thick, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path, Gold, style = pen)
    drawPath(Path().apply { moveTo(tip.x + a.x, tip.y + a.y); lineTo(tip.x, tip.y); lineTo(tip.x + b.x, tip.y + b.y) }, Gold, style = pen)
}

/**
 * Lies over the [Deck] and takes every touch. [go], or the flask itself, leads to the page it speaks of; [leave], or
 * the dial, lets the radio be used.
 */
@Composable
fun Intro(title: String, lines: List<String>, go: String, later: String, onGo: () -> Unit, onLeave: () -> Unit) {
    Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val upright = maxHeight > maxWidth
            // a phone on its side is too low for the card to stand under the dial, so it stands beside it
            val low = !upright && maxHeight < 480.dp
            val wide = constraints.maxWidth.toFloat()
            val tall = constraints.maxHeight.toFloat()
            // drawn for a phone of 360 by 780 and a window of 1100 by 810, and enlarged or reduced with the radio
            val k = if (low) LocalDensity.current.density else if (upright) minOf(wide / 360f, tall / 780f) else minOf(wide / 1100f, tall / 810f)
            val density = Density(k, LocalDensity.current.fontScale.coerceIn(1f, 1.15f))
            val plate = if (upright) Plates.Phone else Plates.Desk
            val lay = Lay(plate, wide, tall)
            val at = lay.on(plate.flask) - Offset(0f, if (upright) 3f * k else 0f)
            val r = if (upright) 31f * k else 112f * lay.sy
            val dial = lay.on(plate.dial).inflate(if (upright) k else 4f * k)
            val top = if (low) 0f else dial.bottom + (if (upright) 34f else 24f) * k
            val across = (if (upright) 324f else if (low) 300f else 640f) * k
            CompositionLocalProvider(LocalDensity provides density) {
                Canvas(Modifier.fillMaxSize()) {
                    val corner = CornerRadius(dial.height * 0.47f)
                    val line = (if (upright) 2f else 3f) * k
                    val hole = Path().apply {
                        fillType = PathFillType.EvenOdd
                        // past the edges too, behind the phone's own bars
                        addRect(Rect(-wide, -tall, wide * 2, tall * 2)); addOval(Rect(at, r)); addRoundRect(RoundRect(dial, corner))
                    }
                    drawPath(hole, Color(0xD9100802))
                    drawCircle(Gold, r, at, style = Stroke(line))
                    drawCircle(Color(0x55FF9A2A), r + 2.2f * line, at, style = Stroke(line * 2.6f))
                    drawRoundRect(Gold, dial.topLeft, dial.size, corner, style = Stroke(line))
                    if (!low) {
                        val thick = (if (upright) 2.6f else 3.5f) * k
                        val barb = (if (upright) 9f else 12f) * k
                        val under = Offset(dial.center.x, dial.bottom + 4f * k)
                        arrow(Path().apply { moveTo(under.x, top); lineTo(under.x, under.y) }, under, Offset(-barb * 0.9f, barb), Offset(barb * 0.9f, barb), thick)
                        if (upright) {
                            // round the right of the dial and in from the side
                            val tip = at + Offset(r + 9f * k, 2f * k)
                            val edge = wide / 2 + across / 2
                            arrow(
                                Path().apply { moveTo(edge - 20f * k, top); cubicTo(edge + 24f * k, top - 90f * k, edge + 20f * k, tip.y + 4f * k, tip.x, tip.y) },
                                tip, Offset(barb * 1.1f, -barb * 0.8f), Offset(barb, barb), thick,
                            )
                        } else {
                            val tip = at + Offset(r * 0.42f, r * 1.14f)
                            val foot = Offset(wide / 2 + across * 0.4f, top)
                            arrow(
                                Path().apply { moveTo(foot.x, foot.y); cubicTo(foot.x + 60f * k, foot.y - 160f * k, tip.x + 80f * k, tip.y + 140f * k, tip.x, tip.y) },
                                tip, Offset(-2f * k, 20f * k), Offset(18f * k, 9f * k), thick,
                            )
                        }
                    }
                }
                fun Modifier.over(box: Rect) = with(density) { offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }.requiredSize(box.width.toDp(), box.height.toDp()) }
                Box(Modifier.over(Rect(at, r)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = go, role = Role.Button, onClick = onGo))
                Box(Modifier.over(dial).clickable(remember { MutableInteractionSource() }, null, onClickLabel = later, role = Role.Button, onClick = onLeave))

                val place = if (low) Modifier.align(Alignment.CenterStart).padding(start = 8.dp) else Modifier.align(Alignment.TopCenter).padding(top = (top / k).dp)
                Column(
                    place.padding(bottom = 6.dp).width((across / k).dp).heightIn(max = with(density) { (tall - top).toDp() })
                        .clip(RoundedCornerShape(25.dp)).background(Gilt).padding(if (upright) 4.dp else 5.dp).clip(RoundedCornerShape(21.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF311B09), Color(0xFF160B03))))
                        .verticalScroll(rememberScrollState()).padding(horizontal = if (upright || low) 20.dp else 30.dp, vertical = if (low) 10.dp else 16.dp),
                    Arrangement.spacedBy(if (low) 6.dp else 10.dp), Alignment.CenterHorizontally,
                ) {
                    val size = if (low) 14 else 16
                    BasicText(title, style = TextStyle(color = Color(0xFFFDE2A3), fontFamily = yellowtail(), fontSize = if (low) 28.sp else 36.sp, textAlign = TextAlign.Center))
                    for (line in lines) BasicText(line, style = TextStyle(color = Milk, fontSize = size.sp, lineHeight = (size * 1.45f).sp, textAlign = TextAlign.Center))
                    Box(
                        Modifier.padding(top = 2.dp).clip(CircleShape).background(Gilt).clickable(role = Role.Button, onClick = onGo).padding(3.dp)
                            .clip(CircleShape).background(Color(0xFF3E210B)).padding(horizontal = 30.dp, vertical = 7.dp),
                    ) { BasicText(go, style = TextStyle(color = Milk, fontFamily = yellowtail(), fontSize = 24.sp)) }
                    BasicText(later, Modifier.clip(CircleShape).border(1.5.dp, Color(0xFF94784A), CircleShape).clickable(role = Role.Button, onClick = onLeave).padding(horizontal = 22.dp, vertical = 7.dp), TextStyle(color = Color(0xFFE8D2A4), fontFamily = yellowtail(), fontSize = 18.sp))
                }
            }
        }
    }
}
