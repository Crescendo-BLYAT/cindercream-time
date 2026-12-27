package com.crescendo.cindertime

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/** The whole set on one screen. It never scrolls: every part takes a share of what there is. */
@Composable
fun Deck(onAbout: () -> Unit, send: (String) -> Unit) {
    Box(Modifier.fillMaxSize().drawBehind { walnut(11) }) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)) {
            val wide = maxWidth > maxHeight
            val gap = 8.dp
            if (wide) {
                val tall = maxHeight > 600.dp
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    Marquee(onAbout, Modifier.fillMaxWidth().weight(if (tall) 0.15f else 0.18f))
                    Row(Modifier.weight(if (tall) 0.62f else 0.57f), Arrangement.spacedBy(gap)) {
                        Sleeper(Modifier.weight(0.24f).fillMaxHeight())
                        Player(send, Modifier.weight(0.52f).fillMaxHeight())
                        Valves(Modifier.weight(0.24f).fillMaxHeight())
                    }
                    Console(1, Modifier.fillMaxWidth().weight(if (tall) 0.23f else 0.25f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    Marquee(onAbout, Modifier.fillMaxWidth().weight(0.11f))
                    Row(Modifier.weight(0.49f), Arrangement.spacedBy(gap)) {
                        Player(send, Modifier.weight(0.68f).fillMaxHeight())
                        Valves(Modifier.weight(0.32f).fillMaxHeight())
                    }
                    Sleeper(Modifier.fillMaxWidth().weight(0.16f))
                    Console(2, Modifier.fillMaxWidth().weight(0.24f))
                }
            }
        }
    }
}

/** "Cinder&Cream [flask] TIME" on a brass-framed plate. The flask opens the about page. */
@Composable
private fun Marquee(onAbout: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.bay(21)) {
        val h = maxHeight
        // letter size from whichever of height and width runs out first
        val big = min(h.value * 0.52f, maxWidth.value / 12.5f)
        val script = TextStyle(
            color = Cream, fontSize = (big / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp,
            fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, shadow = Shadow(Color(0xC0FF9E3D), Offset.Zero, 22f),
        )
        Row(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterVertically) {
            BasicText("Cinder&Cream", style = script, maxLines = 1)
            Box(
                Modifier.padding(horizontal = 6.dp).fillMaxHeight().width(h * 0.56f).clickable(role = Role.Button, onClickLabel = "About this app", onClick = onAbout),
                Alignment.Center,
            ) { Image(painterResource(R.drawable.flask), "About Cinder&Cream Time", Modifier.fillMaxSize().padding(vertical = 3.dp), contentScale = ContentScale.Fit) }
            BasicText(
                "TIME", maxLines = 1,
                style = script.copy(color = Color(0xFFFFB9A8), fontFamily = FontFamily.Serif, letterSpacing = 6.sp, fontSize = script.fontSize * 0.72f, shadow = Shadow(Color(0xE0E0301E), Offset.Zero, 22f)),
            )
        }
    }
}

/** The dial, the speaker cloth and the piano keys. */
@Composable
private fun Player(send: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val assets = LocalContext.current.assets
    Column(modifier.bay(31).padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Dial(
            Radio.station,
            { if (it != Radio.station) { Radio.station = it; Radio.save(); Engine.tuning(assets); refreshWidgets(context); if (Radio.playing) send(SHOW) } },
            Modifier.fillMaxWidth().weight(0.34f),
        )
        Box(Modifier.fillMaxWidth().weight(0.42f), Alignment.Center) {
            Grille(Modifier.fillMaxSize())
            Column(Modifier.fillMaxWidth(0.8f).drawBehind {
                drawRoundRect(Cream, cornerRadius = CornerRadius(6.dp.toPx()))
                drawRoundRect(BrassDark, cornerRadius = CornerRadius(6.dp.toPx()), style = Stroke(2.dp.toPx()))
            }.padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val name = Radio.record.ifEmpty { Stations[Radio.station].second }
                Label(if (Radio.playing) "NOW PLAYING" else "THE SET IS RESTING", 10f, Oxblood)
                Label(name.replaceFirstChar { it.uppercase() }, 18f, Ink)
            }
        }
        Row(Modifier.fillMaxWidth().weight(0.24f), Arrangement.spacedBy(8.dp)) {
            PianoKey(if (Radio.playing) "PAUSE" else "PLAY", if (Radio.playing) Glyph.Pause else Glyph.Play, Radio.playing) { Engine.key(assets); send(TOGGLE) }
            PianoKey("NEXT", Glyph.Next, false) { Engine.key(assets); send(NEXT) }
        }
    }
}

@Composable
private fun Label(text: String, size: Float, color: Color) = BasicText(
    text, maxLines = 1, softWrap = false,
    style = TextStyle(color = color, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
    autoSize = TextAutoSize.StepBased(6.sp, size.sp, 0.5.sp),
)

/** A back-lit tuning glass. Tap a station and the needle travels to it. */
@Composable
private fun Dial(station: Int, onPick: (Int) -> Unit, modifier: Modifier) {
    val needle by animateFloatAsState(station.toFloat(), spring(dampingRatio = 0.6f, stiffness = 120f), label = "needle")
    Box(
        modifier
            .semantics { contentDescription = "Station ${Stations[station].second}"; onClick("Next station") { onPick((station + 1) % Stations.size); true } }
            .pointerInput(station) { detectTapGestures { onPick((it.x / size.width * Stations.size).toInt().coerceIn(Stations.indices)) } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(10.dp.toPx())
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7A4A14), Color(0xFFE8A24A), Color(0xFFFFD58A), Color(0xFFB8741F))), cornerRadius = r)
            val y = size.height * 0.52f
            val ticks = 60
            for (i in 0..ticks) {
                val x = size.width * (0.04f + 0.92f * i / ticks)
                drawLine(Ink.copy(alpha = 0.7f), Offset(x, y), Offset(x, y + size.height * if (i % 5 == 0) 0.16f else 0.08f), 1.dp.toPx())
            }
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
            }
            val cell = size.width / Stations.size
            // one letter size for every station: the longest word decides it
            paint.textSize = min(size.height * 0.17f, 100f)
            val widest = Stations.flatMap { it.second.uppercase().split(" ") }.maxOf { paint.measureText(it) }
            if (widest > cell * 0.9f) paint.textSize *= cell * 0.9f / widest
            Stations.forEachIndexed { i, (_, name) ->
                paint.color = (if (i == station) Oxblood else Ink).toArgb()
                val words = name.uppercase().split(" ")
                words.forEachIndexed { line, w -> drawContext.canvas.nativeCanvas.drawText(w, cell * (i + 0.5f), size.height * 0.2f + line * paint.textSize * 1.1f, paint) }
            }
            paint.color = Ink.toArgb(); paint.textSize = size.height * 0.12f
            listOf("88", "92", "96", "100", "104", "108").forEachIndexed { i, s -> drawContext.canvas.nativeCanvas.drawText(s, size.width * (0.06f + 0.176f * i), size.height * 0.88f, paint) }
            val x = cell * (needle + 0.5f)
            drawLine(Color.Black.copy(alpha = 0.3f), Offset(x + 3.dp.toPx(), 0f), Offset(x + 3.dp.toPx(), size.height), 2.5.dp.toPx())
            drawLine(Color(0xFFC02012), Offset(x, 0f), Offset(x, size.height), 2.5.dp.toPx())
            // glass
            drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.1f))), cornerRadius = r)
            drawRoundRect(BrassFill, cornerRadius = r, style = Stroke(4.dp.toPx()))
        }
    }
}

/** Woven speaker cloth behind brass bars. */
@Composable
private fun Grille(modifier: Modifier) = Canvas(modifier) {
    val r = CornerRadius(10.dp.toPx())
    drawRoundRect(Color(0xFF231509), cornerRadius = r)
    clipRect {
        val step = 6.dp.toPx()
        var x = 0f
        while (x < size.width) { drawLine(Color(0xFF8A6A3C).copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), step * 0.35f); x += step }
        var y = 0f
        while (y < size.height) { drawLine(Color(0xFFB08A50).copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), step * 0.35f); y += step }
        val glow = (Radio.levels.all * 4f).coerceIn(0f, 1f)
        drawRect(Brush.radialGradient(listOf(Amber.copy(alpha = 0.1f + glow * 0.2f), Color.Transparent), center, size.maxDimension * 0.55f))
        for (i in listOf(0.06f, 0.11f, 0.89f, 0.94f)) drawLine(BrassFill, Offset(size.width * i, 0f), Offset(size.width * i, size.height), 3.dp.toPx())
    }
    drawRoundRect(BrassFill, cornerRadius = r, style = Stroke(2.dp.toPx()))
}

private enum class Glyph { Play, Pause, Next }

@Composable
private fun RowScope.PianoKey(label: String, glyph: Glyph, lit: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    Box(
        Modifier.weight(1f).fillMaxHeight()
            .clickable(touch, null, role = Role.Button, onClick = onClick)
            .drawBehind {
                val r = CornerRadius(8.dp.toPx())
                val sink = if (down || lit) 3.dp.toPx() else 0f
                drawRoundRect(Color.Black, Offset(0f, 4.dp.toPx()), size.copy(height = size.height - 4.dp.toPx()), r)
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color(0xFFFFF4DA), Cream, Color(0xFFC9AE7C))),
                    Offset(0f, sink), size.copy(height = size.height - 5.dp.toPx()), r,
                )
                drawCircle(if (lit) Amber else Ink.copy(alpha = 0.25f), 3.dp.toPx(), Offset(size.width - 10.dp.toPx(), 9.dp.toPx() + sink))
            }.semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.width(14.dp).height(14.dp)) {
                val w = size.width
                when (glyph) {
                    Glyph.Play -> drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(w, w / 2); lineTo(0f, w); close() }, Ink)
                    Glyph.Pause -> { drawRect(Ink, Offset(w * 0.1f, 0f), Size(w * 0.28f, w)); drawRect(Ink, Offset(w * 0.62f, 0f), Size(w * 0.28f, w)) }
                    Glyph.Next -> {
                        drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(w * 0.75f, w / 2); lineTo(0f, w); close() }, Ink)
                        drawRect(Ink, Offset(w * 0.78f, 0f), Size(w * 0.22f, w))
                    }
                }
            }
            BasicText(label, maxLines = 1, style = TextStyle(color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 2.sp))
        }
    }
}

/** Three valves behind a window. They warm up with the set and breathe with the music. */
@Composable
private fun Valves(modifier: Modifier) {
    val on by animateFloatAsState(if (Radio.playing) 1f else 0f, spring(stiffness = 4f), label = "warm up")
    val l = Radio.levels
    val soft = spring<Float>(stiffness = 90f)
    val all by animateFloatAsState((l.all * 4f).coerceIn(0f, 1f), soft, label = "all")
    val low by animateFloatAsState((l.low * 6f).coerceIn(0f, 1f), soft, label = "low")
    val high by animateFloatAsState((l.high * 14f).coerceIn(0f, 1f), soft, label = "high")
    Column(modifier.bay(41, ornate = false).padding(10.dp).semantics { contentDescription = "Valve window" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val r = CornerRadius(minOf(size.width / 2, 36.dp.toPx()), minOf(size.width / 2, 36.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF070403), Color(0xFF1C0E06))), cornerRadius = r)
            val heat = 0.16f + on * 0.34f
            fun glow(x: Float) = (heat + x * 0.5f * on).coerceIn(0f, 1f)
            clipRect {
                val tallWindow = size.height > size.width * 1.7f
                if (tallWindow) {
                    // one large valve above two small ones
                    val bigH = size.height * 0.56f
                    val bigW = min(size.width * 0.66f, bigH * 0.55f)
                    valveTube(Rect(Offset((size.width - bigW) / 2, size.height * 0.04f), Size(bigW, bigH)), glow(all))
                    val h = size.height * 0.34f
                    val w = min(size.width * 0.46f, h * 0.55f)
                    valveTube(Rect(Offset(size.width * 0.26f - w / 2, size.height * 0.63f), Size(w, h)), glow(low))
                    valveTube(Rect(Offset(size.width * 0.74f - w / 2, size.height * 0.63f), Size(w, h)), glow(high))
                } else {
                    val h = size.height * 0.86f
                    val w = min(size.width * 0.34f, h * 0.55f)
                    listOf(low, all, high).forEachIndexed { i, v ->
                        val th = if (i == 1) h else h * 0.84f
                        valveTube(Rect(Offset(size.width * (0.18f + 0.32f * i) - w / 2, size.height * 0.93f - th), Size(w, th)), glow(v))
                    }
                }
            }
            drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent, Color.Transparent)), cornerRadius = r)
            drawRoundRect(BrassFill, cornerRadius = r, style = Stroke(4.dp.toPx()))
            val s = 3.5.dp.toPx()
            screw(Offset(s * 2.5f, size.height - s * 2.5f), s, 30f); screw(Offset(size.width - s * 2.5f, size.height - s * 2.5f), s, -55f)
        }
        BoxWithConstraints { Engraved(if (maxWidth < 110.dp) "VALVES" else "VALVE AMPLIFIER", 11.sp, Modifier.fillMaxWidth().padding(top = 4.dp)) }
    }
}

/** The sleep timer: a tape deck that winds from one reel to the other and fades the music out. Tap to set. */
@Composable
private fun Sleeper(modifier: Modifier) {
    val assets = LocalContext.current.assets
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var turn by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Radio.playing, Radio.sleepAt) {
        var last = 0L
        while (Radio.playing || Radio.sleepAt != 0L) {
            withFrameNanos { t ->
                if (Radio.playing && last != 0L) turn = (turn + (t - last) / 1e9f * 80f) % 360f
                last = t
            }
            now = SystemClock.elapsedRealtime()
            // a timer that runs out while the set is paused has nothing left to stop
            if (!Radio.playing && Radio.sleepAt != 0L && now >= Radio.sleepAt) Radio.clearSleep()
        }
    }
    val total = Radio.sleepMinutes * 60_000f
    val left = if (Radio.sleepAt == 0L) 0L else (Radio.sleepAt - now).coerceAtLeast(0)
    val done = if (total == 0f) 0f else 1f - left / total
    val text = if (Radio.sleepAt == 0L) "OFF" else "%d:%02d".format(left / 60_000, left / 1000 % 60)
    val press = { Engine.key(assets); Radio.nextSleep() }
    BoxWithConstraints(
        modifier.bay(51).clickable(role = Role.Button, onClickLabel = "Change the sleep timer", onClick = press)
            .semantics(mergeDescendants = true) { contentDescription = "Sleep timer, $text" }.padding(10.dp),
    ) {
        val across = maxWidth > maxHeight * 2
        val reels = @Composable { m: Modifier ->
            Canvas(m) {
                if (size.height > size.width * 1.1f) {
                    val r = min(size.width * 0.36f, size.height * 0.23f)
                    val a = Offset(size.width / 2, size.height * 0.26f); val b = Offset(size.width / 2, size.height * 0.74f)
                    drawLine(Color(0xFF4A2C16), a + Offset(r * 0.8f, 0f), b + Offset(r * 0.8f, 0f), 2.dp.toPx())
                    reel(a, r, 1f - done, turn); reel(b, r, done, turn * 1.3f)
                } else {
                    val r = min(size.width * 0.23f, size.height * 0.46f)
                    val a = Offset(size.width / 2 - r * 1.15f, size.height / 2); val b = Offset(size.width / 2 + r * 1.15f, size.height / 2)
                    drawLine(Color(0xFF4A2C16), a + Offset(0f, r * 0.85f), b + Offset(0f, r * 0.85f), 2.dp.toPx(), StrokeCap.Round)
                    reel(a, r, 1f - done, turn); reel(b, r, done, turn * 1.3f)
                }
            }
        }
        val words = @Composable { m: Modifier ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Engraved("SLEEP REEL", 12.sp, Modifier.fillMaxWidth())
                Engraved(text, 22.sp, Modifier.fillMaxWidth(), if (Radio.sleepAt == 0L) Brass else Amber)
                Engraved("tap to wind", 11.sp, Modifier.fillMaxWidth(), Cream.copy(alpha = 0.7f), italic = true)
            }
        }
        if (across) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            reels(Modifier.weight(0.62f).fillMaxHeight()); words(Modifier.weight(0.38f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            reels(Modifier.fillMaxWidth().weight(1f)); words(Modifier.fillMaxWidth())
        }
    }
}

/** Volume, the valve's tone and warmth, and the room around the music. */
@Composable
private fun Console(rows: Int, modifier: Modifier) {
    val assets = LocalContext.current.assets
    val t = Radio.tone
    val knobs: List<Triple<String, Float, (Float) -> Tone>> = listOf(
        Triple("VOLUME", t.volume) { v -> Radio.tone.copy(volume = v) },
        Triple("BASS", t.bass) { v -> Radio.tone.copy(bass = v) },
        Triple("TREBLE", t.treble) { v -> Radio.tone.copy(treble = v) },
        Triple("WARMTH", t.warmth) { v -> Radio.tone.copy(warmth = v) },
        Triple("RAIN", t.rain) { v -> Radio.tone.copy(rain = v) },
        Triple("CRACKLE", t.crackle) { v -> Radio.tone.copy(crackle = v) },
        Triple("CAFÉ", t.cafe) { v -> Radio.tone.copy(cafe = v) },
    )
    val perRow = if (rows == 1) listOf(knobs) else listOf(knobs.take(4), knobs.drop(4))
    Column(modifier.bay(61).padding(horizontal = 14.dp, vertical = 6.dp)) {
        for (row in perRow) Row(Modifier.fillMaxWidth().weight(1f), Arrangement.SpaceEvenly) {
            for ((label, value, set) in row) Knob(label, value, { Radio.tone = set(it) }, { Engine.knob(assets) }, Modifier.weight(1f).fillMaxHeight())
        }
    }
}
