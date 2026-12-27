package com.crescendo.cindertime

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The whole set on one screen. It never scrolls: every part takes a share of what there is. */
@Composable
fun Deck(onAbout: () -> Unit, send: (String) -> Unit) {
    val art = rememberArt()
    Box(Modifier.fillMaxSize().drawBehind { cabinet(art) }) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp), Alignment.Center) {
            val wide = maxWidth > maxHeight
            // lettering grows with the set, so a tablet's labels are not a phone's
            val density = LocalDensity.current
            val grow = (min(maxWidth.value, maxHeight.value) / 400f).coerceIn(1f, 1.7f)
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * grow)) {
            val gap = if (min(maxWidth.value, maxHeight.value) > 500f) 18.dp else 10.dp
            if (wide) {
                Column(Modifier.widthIn(max = maxHeight * 2.3f).fillMaxSize(), Arrangement.spacedBy(gap)) {
                    Marquee(onAbout, Modifier.fillMaxWidth().weight(0.17f))
                    Row(Modifier.weight(0.56f), Arrangement.spacedBy(gap)) {
                        Speaker(art, Modifier.weight(0.31f).fillMaxHeight())
                        Column(Modifier.weight(0.46f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                            Dial(art, send, Modifier.fillMaxWidth().weight(0.64f))
                            Keys(art, send, Modifier.fillMaxWidth().weight(0.36f))
                        }
                        Valve(art, Modifier.weight(0.23f).fillMaxHeight())
                    }
                    Knobs(art, 1, Modifier.fillMaxWidth().weight(0.27f))
                }
            } else {
                Column(Modifier.widthIn(max = maxHeight * 0.75f).fillMaxSize(), Arrangement.spacedBy(gap)) {
                    Marquee(onAbout, Modifier.fillMaxWidth().weight(0.09f))
                    Dial(art, send, Modifier.fillMaxWidth().weight(0.19f))
                    Row(Modifier.weight(0.36f), Arrangement.spacedBy(gap)) {
                        Speaker(art, Modifier.weight(0.6f).fillMaxHeight())
                        Valve(art, Modifier.weight(0.4f).fillMaxHeight())
                    }
                    Keys(art, send, Modifier.fillMaxWidth().weight(0.1f))
                    Knobs(art, 2, Modifier.fillMaxWidth().weight(0.26f))
                }
            }
            }
        }
    }
}

/** Lacquered veneer to the very edges, rounded over where the cabinet turns away. */
private fun DrawScope.cabinet(art: Art) {
    cover(art.wood)
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center, size.maxDimension * 0.72f))
    val edge = 5.dp.toPx()
    val r = CornerRadius(22.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = 0.6f), Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), r, style = Stroke(edge))
    drawRoundRect(Brush.linearGradient(listOf(Color(0x66FFD9B0), Color(0x05FFD9B0), Color(0x33FFD9B0))), Offset(edge, edge), Size(size.width - 2 * edge, size.height - 2 * edge), r, style = Stroke(1.5.dp.toPx()))
}

/** "Cinder&Cream [flask] TIME" in raised brass. The flask opens the about page. */
@Composable
private fun Marquee(onAbout: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier, Alignment.Center) {
        // the three pieces side by side are about 9.3 times as wide as the row is high
        val h = minOf(maxHeight, maxWidth / 8.6f)
        Row(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterVertically) {
            Image(painterResource(R.drawable.script), "Cinder&Cream", Modifier.widthIn(max = h * 5.4f).weight(5.4f, false))
            Box(
                Modifier.padding(horizontal = h * 0.1f).weight(0.95f, false).widthIn(max = h).aspectRatio(0.72f)
                    .drawBehind { drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = 0.35f), Color.Transparent), center, size.maxDimension * 0.7f), size.maxDimension * 0.7f) }
                    .clickable(role = Role.Button, onClickLabel = "About this app", onClick = onAbout),
                Alignment.Center,
            ) { Image(painterResource(R.drawable.flask), "About Cinder&Cream Time", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Image(painterResource(R.drawable.time), "Time", Modifier.widthIn(max = h * 2.1f).weight(2.1f, false).padding(vertical = h * 0.06f))
        }
    }
}

/** The back-lit tuning glass. Tap a station and the needle travels to it. */
@Composable
private fun Dial(art: Art, send: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val station = Radio.station
    val needle by animateFloatAsState(station.toFloat(), spring(dampingRatio = 0.62f, stiffness = 90f), label = "needle")
    val lamp by animateFloatAsState(if (Radio.playing) 1f else 0.62f, spring(stiffness = 12f), label = "lamp")
    val serif = remember { android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD) }
    val pick = { it: Int ->
        if (it != Radio.station) {
            Radio.station = it; Radio.save(); Engine.tuning(context); refreshWidgets(context)
            if (Radio.playing) send(SHOW)
        }
    }
    Canvas(
        modifier
            .semantics { contentDescription = "Station ${Stations[station].second}"; onClick("Next station") { pick((station + 1) % Stations.size); true } }
            .pointerInput(station) { detectTapGestures { pick((it.x / size.width * Stations.size).toInt().coerceIn(Stations.indices)) } },
    ) {
        val corner = min(size.height * 0.3f, 34.dp.toPx())
        recess(corner, 7.dp.toPx())
        val inset = corner * 0.42f
        val glass = Size(size.width - 2 * inset, size.height - 2 * inset)
        val at = Offset(inset, inset)
        drawRect(Color(0xFF241204), at, glass)
        drawRect(Color(0xFF9A5A16).copy(alpha = lamp), at, glass)
        // two little bulbs behind the scale
        for (x in listOf(0.27f, 0.73f)) {
            val c = Offset(at.x + glass.width * x, at.y + glass.height * 0.55f)
            clipRect(at.x, at.y, at.x + glass.width, at.y + glass.height) {
                drawCircle(Brush.radialGradient(0f to Color(0xFFFFE7AE).copy(alpha = lamp), 0.45f to Color(0xFFE89A38).copy(alpha = lamp * 0.9f), 1f to Color(0xFF6A3608).copy(alpha = 0f), center = c, radius = glass.width * 0.46f), glass.width * 0.46f, c)
            }
        }
        val ink = lerpColor(Color(0xFFD8A860), Ink, lamp)
        val cell = glass.width / Stations.size
        val y = at.y + glass.height * 0.56f
        drawLine(ink, Offset(at.x + glass.width * 0.04f, y), Offset(at.x + glass.width * 0.96f, y), 1.dp.toPx())
        for (i in 0..60) {
            val x = at.x + glass.width * (0.04f + 0.92f * i / 60)
            drawLine(ink, Offset(x, y), Offset(x, y + glass.height * if (i % 5 == 0) 0.13f else 0.07f), 1.dp.toPx())
        }
        val paint = android.graphics.Paint().apply { isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; typeface = serif }
        paint.textSize = glass.height * 0.165f
        val widest = Stations.flatMap { it.second.uppercase().split(" ") }.maxOf { paint.measureText(it) }
        if (widest > cell * 0.86f) paint.textSize *= cell * 0.86f / widest
        Stations.forEachIndexed { i, (_, name) ->
            paint.color = (if (i == station) lerpColor(Amber, Color(0xFF8E1C0C), lamp) else ink).toArgb()
            name.uppercase().split(" ").forEachIndexed { line, word ->
                drawContext.canvas.nativeCanvas.drawText(word, at.x + cell * (i + 0.5f), at.y + glass.height * 0.22f + line * paint.textSize * 1.12f, paint)
            }
        }
        paint.color = ink.toArgb(); paint.textSize = minOf(glass.height * 0.11f, glass.width * 0.036f)
        listOf("530", "600", "700", "850", "1000", "1200", "1400", "1600").forEachIndexed { i, s ->
            drawContext.canvas.nativeCanvas.drawText(s, at.x + glass.width * (0.07f + 0.123f * i), at.y + glass.height * 0.86f, paint)
        }
        val x = at.x + cell * (needle + 0.5f)
        drawLine(Color.Black.copy(alpha = 0.35f), Offset(x + 3.dp.toPx(), at.y), Offset(x + 3.dp.toPx(), at.y + glass.height), 2.dp.toPx())
        drawLine(Needle, Offset(x, at.y), Offset(x, at.y + glass.height), 2.5.dp.toPx())
        drawRect(Glass, at, glass)
        bezel(art, corner)
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

/** Woven speaker cloth behind brass rails, with the record's name on a brass plate. */
@Composable
private fun Speaker(art: Art, modifier: Modifier) {
    val cloth = remember(art) { clothBrush(art) }
    BoxWithConstraints(
        modifier.drawBehind {
            val corner = min(min(size.width, size.height) * 0.22f, 42.dp.toPx())
            recess(corner, 7.dp.toPx())
            val inset = corner * 0.4f
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            val at = Offset(inset, inset)
            drawRect(cloth, at, box)
            val loud = (Radio.levels.low * 5f).coerceIn(0f, 1f)
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.03f + loud * 0.05f), Color.Black.copy(alpha = 0.55f)), center, size.maxDimension * 0.62f), at, box)
            // three turned brass rails
            val w = 4.dp.toPx()
            for (f in listOf(0.2f, 0.8f)) {
                val x = at.x + box.width * f
                drawLine(Color.Black.copy(alpha = 0.5f), Offset(x + w * 0.7f, at.y), Offset(x + w * 0.7f, at.y + box.height), w)
                drawRect(Brush.horizontalGradient(listOf(Color(0xFF5C3A10), BrassLight, Color(0xFF7A5018)), x - w / 2, x + w / 2), Offset(x - w / 2, at.y), Size(w, box.height))
            }
            bezel(art, corner)
        },
        Alignment.BottomCenter,
    ) {
        Box(
            Modifier.padding(bottom = maxHeight * 0.1f).fillMaxWidth(0.84f).aspectRatio(936f / 260f)
                .drawBehind { picture(art.plate, Offset.Zero, size) },
            Alignment.Center,
        ) {
            Column(Modifier.fillMaxWidth(0.78f), horizontalAlignment = Alignment.CenterHorizontally) {
                Label(if (Radio.playing) "NOW PLAYING" else "THE SET IS RESTING", 10.sp, Ink.copy(alpha = 0.75f), spacing = 1.5.sp)
                Label(Radio.record.ifEmpty { "Press play" }, 24.sp, Ink, family = yellowtail(), bold = false)
            }
        }
        Box(Modifier.fillMaxSize().padding(bottom = maxHeight * 0.3f), Alignment.Center) {
            Image(painterResource(R.drawable.flask), null, Modifier.fillMaxSize(0.46f), alpha = 0.12f, colorFilter = ColorFilter.tint(Ink))
        }
    }
}

/** One valve behind a window. It warms up with the set and breathes with the music. */
@Composable
private fun Valve(art: Art, modifier: Modifier) {
    val on by animateFloatAsState(if (Radio.playing) 1f else 0f, spring(stiffness = 3f), label = "warm up")
    val loud by animateFloatAsState((Radio.levels.all * 6f).coerceIn(0f, 1f), spring(stiffness = 70f), label = "glow")
    val low by animateFloatAsState((Radio.levels.low * 7f).coerceIn(0f, 1f), spring(stiffness = 120f), label = "bass")
    Canvas(modifier.semantics { contentDescription = "Valve window" }) {
        val corner = min(size.width * 0.3f, 44.dp.toPx())
        recess(corner, 7.dp.toPx())
        val inset = corner * 0.4f
        val box = Size(size.width - 2 * inset, size.height - 2 * inset)
        val at = Offset(inset, inset)
        // the whole valve is shown; the wall behind it fills what is left
        drawRect(Color(0xFF130805), at, box)
        val k = min(box.width / art.cold.width * 1.12f, box.height / art.cold.height)
        val tube = Size(art.cold.width * k, art.cold.height * k)
        val place = Offset(at.x + (box.width - tube.width) / 2, at.y + box.height - tube.height)
        clipRect(at.x, at.y, at.x + box.width, at.y + box.height) {
            // the wall behind the valve carries on into whatever the window has left over
            fun wall(image: ImageBitmap, alpha: Float) {
                fun strip(from: IntOffset, size: IntSize, x: Float, y: Float, w: Float, h: Float) {
                    if (w > 0.5f && h > 0.5f) drawImage(image, from, size, IntOffset(x.toInt(), y.toInt()), IntSize(w.toInt() + 2, h.toInt() + 2), alpha = alpha)
                }
                val side = place.x - at.x
                strip(IntOffset.Zero, IntSize(image.width, 16), place.x, at.y, tube.width, place.y - at.y)
                strip(IntOffset.Zero, IntSize(16, image.height), at.x, place.y, side, tube.height)
                strip(IntOffset(image.width - 16, 0), IntSize(16, image.height), place.x + tube.width - 1, place.y, side, tube.height)
                strip(IntOffset.Zero, IntSize(16, 16), at.x, at.y, side, place.y - at.y)
                strip(IntOffset(image.width - 16, 0), IntSize(16, 16), place.x + tube.width - 1, at.y, side, place.y - at.y)
            }
            wall(art.cold, 1f)
            picture(art.cold, place, tube)
            // an idle glow once warm, then more with the music
            val heat = (on * (0.68f + 0.32f * maxOf(loud, low))).coerceIn(0f, 1f)
            wall(art.hot, heat)
            picture(art.hot, place, tube, alpha = heat)
            val c = Offset(place.x + tube.width / 2, place.y + tube.height * 0.5f)
            val r = tube.width * (0.75f + 0.2f * loud)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF7A18).copy(alpha = on * (0.20f + 0.35f * loud)), Color.Transparent), c, r), r, c, blendMode = BlendMode.Plus)
            // the wall darkens towards the edges of the window
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)), c, box.maxDimension * 0.66f), at, box)
        }
        drawRect(Glass, at, box)
        bezel(art, corner)
        // and its light spills over the brass
        drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = on * (0.05f + 0.12f * loud)), Color.Transparent), center, size.maxDimension * 0.7f), size.maxDimension * 0.7f, blendMode = BlendMode.Plus)
    }
}

/** Play, next and the sleep timer, on ivory piano keys. */
@Composable
private fun Keys(art: Art, send: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Radio.playing, Radio.sleepAt) {
        while (Radio.sleepAt != 0L) {
            now = SystemClock.elapsedRealtime()
            // a timer that runs out while the set is paused has nothing left to stop
            if (!Radio.playing && now >= Radio.sleepAt) Radio.clearSleep()
            kotlinx.coroutines.delay(500)
        }
    }
    val left = if (Radio.sleepAt == 0L) 0L else (Radio.sleepAt - now).coerceAtLeast(0)
    Row(
        modifier.drawBehind {
            recess(10.dp.toPx(), 5.dp.toPx())
            drawRoundRect(Color(0xFF150A04), cornerRadius = CornerRadius(10.dp.toPx()))
        }.padding(5.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        Key(art, if (Radio.playing) "PAUSE" else "PLAY", if (Radio.playing) "\u275A\u275A" else "\u25B6\uFE0E", Radio.playing) { Engine.key(context); send(TOGGLE) }
        Key(art, "NEXT", "\u25B6\uFE0E\u2759", false) { Engine.key(context); send(NEXT) }
        Key(art, if (left == 0L) "SLEEP" else "%d:%02d".format(left / 60_000, left / 1000 % 60), "\u263E", Radio.sleepAt != 0L) { Engine.key(context); Radio.nextSleep() }
    }
}

@Composable
private fun RowScope.Key(art: Art, label: String, mark: String, latched: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val down = pressed || latched
    Box(
        Modifier.weight(1f).fillMaxHeight()
            .clickable(touch, null, role = Role.Button, onClick = onClick)
            .drawBehind { nine(if (down) art.keyDown else art.key, 70, minOf(size.height * 0.3f, 22.dp.toPx())) }
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(mark, 13.sp, if (latched) Needle else Ink)
            Label(label, 14.sp, Ink, family = limelight(), bold = false, spacing = 1.sp)
        }
    }
}

private class Setting(val label: String, val value: Float, val set: (Float) -> Tone)

/** Volume and tone on one side, the room around the music on the other. */
@Composable
private fun Knobs(art: Art, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    val t = Radio.tone
    val knobs = listOf(
        Setting("VOLUME", t.volume) { Radio.tone.copy(volume = it) },
        Setting("BASS", t.bass) { Radio.tone.copy(bass = it) },
        Setting("TREBLE", t.treble) { Radio.tone.copy(treble = it) },
        Setting("WARMTH", t.warmth) { Radio.tone.copy(warmth = it) },
        Setting("RAIN", t.rain) { Radio.tone.copy(rain = it) },
        Setting("CRACKLE", t.crackle) { Radio.tone.copy(crackle = it) },
        Setting("CAFÉ", t.cafe) { Radio.tone.copy(cafe = it) },
    )
    val all: List<@Composable (Modifier) -> Unit> = knobs.map<Setting, @Composable (Modifier) -> Unit> { k ->
        { m -> Knob(art, k.label, k.value, { Radio.tone = k.set(it) }, { Engine.knob(context) }, m) }
    }
    // the eighth place holds a little pile of beans
    val beans: @Composable (Modifier) -> Unit = { m ->
        Canvas(m) {
            val h = min(size.height * 0.5f, size.width * 0.55f)
            val w = h * art.bean.width / art.bean.height
            for ((dx, dy, turn) in listOf(Triple(-0.55f, 0.12f, -32f), Triple(0.5f, 0.2f, 41f), Triple(-0.02f, -0.3f, 8f))) {
                val at = Offset(center.x + dx * w - w / 2, center.y + dy * h - h / 2)
                rotate(turn, Offset(at.x + w / 2, at.y + h / 2)) { picture(art.bean, at, Size(w, h)) }
            }
        }
    }
    val places = all + beans
    Column(modifier, Arrangement.SpaceEvenly) {
        for (row in places.chunked(if (rows == 1) 8 else 4)) {
            Row(Modifier.fillMaxWidth().weight(1f)) { for (place in row) place(Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

/** A bakelite knob with a brass cap. Drag up or right to turn it up. */
@Composable
private fun Knob(art: Art, label: String, value: Float, onTurn: (Float) -> Unit, onDetent: () -> Unit, modifier: Modifier) {
    val now by rememberUpdatedState(value)
    val turn by rememberUpdatedState(onTurn)
    val click by rememberUpdatedState(onDetent)
    Column(
        modifier.semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
            setProgress { turn(it.coerceIn(0f, 1f)); true }
        }.pointerInput(Unit) {
            var v = 0f
            detectDragGestures(onDragStart = { v = now }) { change, d ->
                change.consume()
                val before = (v * 20).toInt()
                v = (v + (d.x - d.y) / 160.dp.toPx()).coerceIn(0f, 1f)
                if ((v * 20).toInt() != before) click()
                turn(v)
            }
        },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val r = min(size.minDimension / 2, 52.dp.toPx())
            val c = center
            for (i in 0..10) {
                val a = (135 + i * 27) * PI / 180
                val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(if (i / 10f <= value + 0.001f) BrassLight else Cream.copy(alpha = 0.22f), c + d * (r * 0.87f), c + d * (r * 0.99f), r * 0.045f, StrokeCap.Round)
            }
            val k = r * 0.82f
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent), c + Offset(k * 0.12f, k * 0.22f), k * 1.15f), k * 1.15f, c + Offset(k * 0.12f, k * 0.22f))
            picture(art.knob, c - Offset(k, k), Size(k * 2, k * 2))
            rotate(-135f + value * 270f, c) {
                drawLine(Color.Black.copy(alpha = 0.35f), c - Offset(-k * 0.02f, k * 0.44f), c - Offset(-k * 0.02f, k * 0.14f), k * 0.11f, StrokeCap.Round)
                drawLine(Ink, c - Offset(0f, k * 0.45f), c - Offset(0f, k * 0.15f), k * 0.09f, StrokeCap.Round)
            }
        }
        Label(label, 11.sp, BrassLight, Modifier.fillMaxWidth(), family = limelight(), bold = false, spacing = 1.sp, shadow = Shadow(Color.Black, Offset(0f, 2f), 3f))
    }
}
