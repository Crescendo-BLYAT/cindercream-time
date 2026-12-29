package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The brass keys of both About pages.

/** The brass of every rim. */
val Rim = Brush.verticalGradient(listOf(Color(0xFFFFEFBD), Color(0xFFBF9852), Color(0xFF72542B), Color(0xFFDBB977)))
val Walnut = Brush.verticalGradient(listOf(Color(0xFF4C2A0F), Color(0xFF271406)))
val Ember = Brush.verticalGradient(listOf(Color(0xFFA63A1C), Color(0xFF5A1C0C)))

/** A brass-rimmed key: an engraved [mark] over its name, or without one, the name alone on a lower key. */
@Composable
fun BrassKey(text: String, mark: String?, fill: Brush, modifier: Modifier, onClick: () -> Unit) {
    val round = RoundedCornerShape(14.dp)
    Box(modifier.height(if (mark == null) 54.dp else 78.dp).clip(round).background(Rim).clickable(role = Role.Button, onClick = onClick).padding(2.5.dp).clip(RoundedCornerShape(12.dp)).background(fill), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (mark != null) Canvas(Modifier.size(24.dp)) { mark(mark) }
            BasicText(text, style = TextStyle(color = Color(0xFFF6E7C8), fontFamily = yellowtail(), fontSize = 21.sp))
        }
    }
}

/** The way back: a chevron and the word, or on a picture, [round] and the chevron alone. */
@Composable
fun BrassBack(round: Boolean = false, onClick: () -> Unit) {
    val shape = if (round) CircleShape else RoundedCornerShape(14.dp)
    Box(
        Modifier.then(if (round) Modifier.size(48.dp) else Modifier.height(46.dp)).clip(shape).background(Rim).clickable(role = Role.Button, onClickLabel = "Back", onClick = onClick)
            .padding(2.5.dp).clip(if (round) CircleShape else RoundedCornerShape(12.dp)).background(Walnut).then(if (round) Modifier.fillMaxSize() else Modifier.fillMaxHeight().padding(start = 10.dp, end = 18.dp)),
        Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(20.dp)) { mark("back") }
            if (!round) BasicText("Back", style = TextStyle(color = Color(0xFFF6E7C8), fontFamily = yellowtail(), fontSize = 21.sp))
        }
    }
}

private fun DrawScope.mark(kind: String) {
    val gold = Color(0xFFFCDFA1)
    val u = size.width / 24f
    val line = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(build: Path.() -> Unit) = drawPath(Path().apply(build), gold, style = line)
    when (kind) {
        "cup" -> {
            p { moveTo(4 * u, 11 * u); lineTo(17 * u, 11 * u); cubicTo(17 * u, 23 * u, 4 * u, 23 * u, 4 * u, 11 * u); close() }
            p { moveTo(17 * u, 12.5f * u); cubicTo(23 * u, 11 * u, 22 * u, 18 * u, 15.5f * u, 18 * u) }
            for (x in listOf(8f, 13f)) p { moveTo(x * u, 8 * u); cubicTo((x - 2) * u, 6 * u, (x + 2) * u, 4 * u, x * u, 2 * u) }
        }
        "back" -> p { moveTo(15 * u, 4 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 20 * u) }
        "stop" -> drawRoundRect(gold, Offset(6 * u, 6 * u), Size(12 * u, 12 * u), CornerRadius(2 * u))
        "phone" -> {
            drawRoundRect(gold, Offset(7 * u, 2 * u), Size(10 * u, 20 * u), CornerRadius(2.5f * u), style = line)
            p { moveTo(10.5f * u, 18.5f * u); lineTo(13.5f * u, 18.5f * u) }
        }
        "computer", "unpair" -> {
            drawRoundRect(gold, Offset(2.5f * u, 4 * u), Size(19 * u, 12.5f * u), CornerRadius(2 * u), style = line)
            p { moveTo(12 * u, 16.5f * u); lineTo(12 * u, 20.5f * u); moveTo(8 * u, 20.5f * u); lineTo(16 * u, 20.5f * u) }
            // a cross on the screen: this computer goes
            if (kind == "unpair") p { moveTo(9.5f * u, 7.75f * u); lineTo(14.5f * u, 12.75f * u); moveTo(14.5f * u, 7.75f * u); lineTo(9.5f * u, 12.75f * u) }
        }
        else -> {
            drawArc(gold, -60f, 290f, false, Offset(4 * u, 4 * u), Size(16 * u, 16 * u), style = line)
            p { moveTo(19.5f * u, 3 * u); lineTo(19 * u, 9 * u); lineTo(13.5f * u, 8 * u) }
        }
    }
}
