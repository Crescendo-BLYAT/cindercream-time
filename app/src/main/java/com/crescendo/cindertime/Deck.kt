package com.crescendo.cindertime

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlin.math.min

/** Where the frequency window's oval ended up, so the inlays in the veneer can be laid around it. */
private var window by mutableStateOf(Rect.Zero)

/** The whole set on one screen. It never scrolls: every part takes a share of what there is. */
@Composable
fun Deck(onAbout: () -> Unit, send: (String) -> Unit) {
    val art = rememberArt()
    val safe = WindowInsets.safeDrawing
    val density = LocalDensity.current
    val way = LocalLayoutDirection.current
    // the part of the glass the system's bars leave to us: the frame and its mounts stay inside it
    fun DrawScope.open() = Rect(
        safe.getLeft(density, way).toFloat(), safe.getTop(density).toFloat(),
        size.width - safe.getRight(density, way), size.height - safe.getBottom(density),
    )
    Box(Modifier.fillMaxSize().drawBehind { cabinet(art, open()) }.drawWithContent { drawContent(); mounts(art, open()) }) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 22.dp, top = 20.dp, end = 22.dp, bottom = 30.dp), Alignment.Center) {
            val wide = maxWidth > maxHeight
            // lettering grows with the set, so a tablet's labels are not a phone's
            val grow = (min(maxWidth.value, maxHeight.value) / 400f).coerceIn(1f, 1.7f)
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * grow)) {
            val gap = if (min(maxWidth.value, maxHeight.value) > 500f) 18.dp else 10.dp
            if (wide && maxHeight < 500.dp) {
                // a phone on its side: the levers get the full height to themselves, so they have room to travel
                Row(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
                    Column(Modifier.weight(0.6f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                        Marquee(onAbout, Modifier.fillMaxWidth().weight(0.16f))
                        Band(art, Modifier.fillMaxWidth().weight(0.07f))
                        Row(Modifier.weight(0.59f), Arrangement.spacedBy(gap)) {
                            Dial(art, send, Modifier.weight(0.68f).fillMaxHeight())
                            Valve(art, Modifier.weight(0.32f).fillMaxHeight())
                        }
                        Keys(art, send, Modifier.fillMaxWidth().weight(0.19f))
                    }
                    Console(art, false, Modifier.weight(0.4f).fillMaxHeight())
                }
            } else if (wide) {
                Column(Modifier.widthIn(max = maxHeight * 2.3f).fillMaxSize(), Arrangement.spacedBy(gap)) {
                    Marquee(onAbout, Modifier.fillMaxWidth().weight(0.16f))
                    Band(art, Modifier.fillMaxWidth().weight(0.06f))
                    Row(Modifier.weight(0.5f), Arrangement.spacedBy(gap)) {
                        Speaker(art, Modifier.weight(0.31f).fillMaxHeight())
                        Column(Modifier.weight(0.46f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                            Dial(art, send, Modifier.fillMaxWidth().weight(0.78f))
                            Keys(art, send, Modifier.fillMaxWidth().weight(0.22f))
                        }
                        Valve(art, Modifier.weight(0.23f).fillMaxHeight())
                    }
                    Console(art, true, Modifier.fillMaxWidth().weight(0.28f))
                }
            } else {
                val short = maxHeight < 660.dp
                Column(Modifier.widthIn(max = maxHeight * 0.75f).fillMaxSize(), Arrangement.spacedBy(gap)) {
                    Marquee(onAbout, Modifier.fillMaxWidth().weight(0.08f).padding(horizontal = 22.dp))
                    Dial(art, send, Modifier.fillMaxWidth().weight(if (short) 0.27f else 0.29f))
                    Band(art, Modifier.fillMaxWidth().weight(if (short) 0.045f else 0.05f))
                    Row(Modifier.weight(if (short) 0.17f else 0.2f), Arrangement.spacedBy(gap)) {
                        Speaker(art, Modifier.weight(0.58f).fillMaxHeight())
                        Valve(art, Modifier.weight(0.42f).fillMaxHeight())
                    }
                    Keys(art, send, Modifier.fillMaxWidth().weight(0.085f))
                    Console(art, false, Modifier.fillMaxWidth().weight(if (short) 0.35f else 0.29f))
                }
            }
            }
        }
    }
}

/** Lacquered veneer to the very edges, rounded over where the cabinet turns away. */
private fun DrawScope.cabinet(art: Art, open: Rect) {
    cover(art.wood)
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center, size.maxDimension * 0.72f))
    // one lamp over the set: warm where it falls, falling away into the lower corners
    val lamp = Offset(size.width * 0.3f, size.height * 0.12f)
    drawRect(Brush.radialGradient(0f to Color(0x33FFD9A0), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f), center = lamp, radius = size.maxDimension * 0.95f))
    marquetry(art, open)
    val band = 7.dp.toPx()
    for (x in listOf(open.left + 7.dp.toPx(), open.right - 7.dp.toPx() - band)) {
        clipRect(x, open.top + 20.dp.toPx(), x + band, open.bottom - 20.dp.toPx()) {
            var y = open.top
            val step = band * art.inlay.height / art.inlay.width
            while (y < open.bottom) { picture(art.inlay, Offset(x, y), Size(band, step), alpha = 0.85f); y += step }
        }
        drawRect(Color.Black.copy(alpha = 0.45f), Offset(x, open.top + 20.dp.toPx()), Size(band, open.height - 40.dp.toPx()), style = Stroke(1.dp.toPx()))
    }
    // the rounded edge of the cabinet, clear of the system's bars
    val edge = 5.dp.toPx()
    val r = CornerRadius(22.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = 0.6f), open.topLeft + Offset(edge / 2, edge / 2), Size(open.width - edge, open.height - edge), r, style = Stroke(edge))
    drawRoundRect(Brush.linearGradient(listOf(Color(0x66FFD9B0), Color(0x05FFD9B0), Color(0x33FFD9B0))), open.topLeft + Offset(edge, edge), Size(open.width - 2 * edge, open.height - 2 * edge), r, style = Stroke(1.5.dp.toPx()))
}

/** A cast brass mount in each rounded corner, standing proud of the veneer. */
private fun DrawScope.mounts(art: Art, open: Rect) {
    val side = (minOf(open.width, open.height) * 0.22f).coerceAtMost(116.dp.toPx())
    val inset = 4.dp.toPx()
    val box = Size(side, side)
    val places = listOf(
        Offset(open.left + inset, open.top + inset), Offset(open.right - inset - side, open.top + inset),
        Offset(open.left + inset, open.bottom - inset - side), Offset(open.right - inset - side, open.bottom - inset - side),
    )
    for ((image, at) in art.corners.zip(places)) {
        cast(image, at, box, 4.dp.toPx())
        picture(image, at, box)
    }
}

/**
 * What keeps the veneer from being a bare board: a sunburst of book-matched slices behind the window, a coffee
 * branch in gilt wire either side of it, a half sunburst over the lettering, and a double pinstripe round the edge.
 */
private fun DrawScope.marquetry(art: Art, open: Rect) {
    val hub = window.center
    if (window.width > 0f) {
        val reach = size.maxDimension * 1.2f
        val gilt = Color(0xFFD9A441)
        for (i in 0 until 28) {
            val from = i * 360f / 28
            if (i % 2 == 0) drawArc(Color(0xFFFFC274).copy(alpha = 0.085f), from, 360f / 28, true, hub - Offset(reach, reach), Size(2 * reach, 2 * reach))
            else drawArc(Color.Black.copy(alpha = 0.13f), from, 360f / 28, true, hub - Offset(reach, reach), Size(2 * reach, 2 * reach))
            val a = Math.toRadians(from.toDouble())
            val way = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
            drawLine(Brush.radialGradient(listOf(gilt.copy(alpha = 0.55f), gilt.copy(alpha = 0.08f)), hub, size.maxDimension * 0.6f), hub, hub + way * reach, 0.8.dp.toPx())
        }
        val tall = window.height * 1.12f
        val wide = tall * art.sprig.width / art.sprig.height
        // in the open beside the window where there is room, tucked behind its shoulder where there is not
        val left = maxOf(window.left - wide * 1.08f, open.left + 13.dp.toPx())
        val at = Offset(left, window.center.y - tall / 2)
        cast(art.sprig, at, Size(wide, tall), 3.dp.toPx())
        picture(art.sprig, at, Size(wide, tall))
        scale(-1f, 1f, window.center) {
            cast(art.sprig, at, Size(wide, tall), 3.dp.toPx())
            picture(art.sprig, at, Size(wide, tall))
        }
    }
    val wide = 90.dp.toPx()
    val tall = wide * art.crest.height / art.crest.width
    val x = open.center.x - wide / 2
    scale(-1f, -1f, Offset(open.center.x, open.top + tall / 2)) { picture(art.crest, Offset(x, open.top), Size(wide, tall)) }
    for ((inset, alpha) in listOf(19.dp to 0.6f, 23.dp to 0.3f)) {
        val d = inset.toPx()
        drawRoundRect(Color(0xFFD9A441).copy(alpha = alpha), open.topLeft + Offset(d, d), Size(open.width - 2 * d, open.height - 2 * d), CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx()))
    }
}

/** "Cinder&Cream [flask] TIME" in raised brass. The flask opens the about page. */
@Composable
private fun Marquee(onAbout: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier, Alignment.Center) {
        // the three pieces side by side are about 9.3 times as wide as the row is high
        val h = minOf(maxHeight, maxWidth / 9.4f)
        val flask = minOf(maxHeight, h * 1.4f)
        Row(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterVertically) {
            Image(loadPicture("script"), "Cinder&Cream", Modifier.widthIn(max = h * 5.4f).weight(5.4f, false))
            Box(
                // the flask's own shape, so none of it is cut off
                Modifier.padding(horizontal = h * 0.1f).height(flask).aspectRatio(250f / 475f, matchHeightConstraintsFirst = true)
                    .drawBehind { drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = 0.35f), Color.Transparent), center, size.maxDimension * 0.7f), size.maxDimension * 0.7f) }
                    .clickable(role = Role.Button, onClickLabel = "About this app", onClick = onAbout),
                Alignment.Center,
            ) { Image(loadPicture("flask"), "About Cinder&Cream Time", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Image(loadPicture("time"), "Time", Modifier.widthIn(max = h * 2.1f).weight(2.1f, false).padding(vertical = h * 0.06f))
        }
    }
}

/** The fluted mint band and its badge, straight off a 1950s set. */
@Composable
private fun Band(art: Art, modifier: Modifier) = Canvas(modifier) {
    val ribs = minOf(size.height * 0.86f, 34.dp.toPx())
    cast(art.wings, Offset(0f, (size.height - ribs) / 2), Size(size.width, ribs), 5.dp.toPx())
    picture(art.wings, Offset(0f, (size.height - ribs) / 2), Size(size.width, ribs))
    val tall = minOf(size.height, 46.dp.toPx())
    val wide = tall * art.badge.width / art.badge.height
    cast(art.badge, Offset((size.width - wide) / 2, (size.height - tall) / 2), Size(wide, tall), 8.dp.toPx())
    picture(art.badge, Offset((size.width - wide) / 2, (size.height - tall) / 2), Size(wide, tall))
}

/**
 * The frequency window: a yellowed card in a bronze oval, lit from behind, with the needle swinging from a
 * hub near the bottom. Tap or sweep across it to tune.
 */
@Composable
private fun Dial(art: Art, send: (String) -> Unit, modifier: Modifier) {
    val hands = rememberHands()
    val station = Radio.station
    // under a finger the needle goes where it is put; let go, it swings home to the station
    val needle by animateFloatAsState(
        Radio.needle ?: bearingOf(Frequencies[station].toFloat()),
        if (Radio.needle != null) spring(stiffness = 2000f) else spring(dampingRatio = 0.55f, stiffness = 70f), label = "needle",
    )
    val lamp by animateFloatAsState(if (Radio.playing) 1f else 0.55f, spring(stiffness = 9f), label = "lamp")
    val breath by animateFloatAsState((Radio.levels.all * 6f).coerceIn(0f, 1f), spring(stiffness = 60f), label = "breath")
    val serif = FontFamily.Serif
    val script = yellowtail()
    val measurer = rememberTextMeasurer(64)
    val pick = { it: Int ->
        if (it != Radio.station) {
            Radio.station = it; Radio.save(); hands.tune()
            if (Radio.playing) send(SHOW)
        }
    }
    // the bearing of a touch as seen from the hub
    val toward = { at: Offset, window: androidx.compose.ui.unit.IntSize ->
        val w = minOf(window.width.toFloat(), window.height * DialShape)
        val h = w / DialShape
        val dx = (at.x - window.width / 2f) / (w * 0.39f)
        val dy = (at.y - ((window.height - h) / 2 + h * Hub)) / (h * 0.525f)
        val degrees = (Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f
        // below the hub, the needle stays at whichever end of the scale is nearer
        if (degrees < 90f) 344f else if (degrees < 196f) 196f else degrees.coerceAtMost(344f)
    }
    val hold = { bearing: Float ->
        val (near, rush) = reception(bearing)
        Radio.needle = bearing
        Radio.static = rush
        pick(near)
    }
    val letGo = { Radio.needle = null; Radio.static = 0f }
    Canvas(
        modifier
            .onGloballyPositioned {
                val b = it.boundsInRoot()
                val w = minOf(b.width, b.height * DialShape)
                window = Rect(b.center - Offset(w / 2, w / DialShape / 2), Size(w, w / DialShape))
            }
            .semantics { contentDescription = "Station ${Stations[station].second}, ${Frequencies[station]} kilohertz"; onClick("Next station") { pick((station + 1) % Stations.size); true } }
            .pointerInput(Unit) { detectTapGestures { pick(reception(toward(it, size)).first) } }
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { hold(toward(it, size)) }, onDragEnd = { letGo() }, onDragCancel = { letGo() }) { change, _ ->
                    change.consume()
                    hold(toward(change.position, size))
                }
            },
    ) {
        val w = minOf(size.width, size.height * DialShape)
        val h = w / DialShape
        val at = Offset((size.width - w) / 2, (size.height - h) / 2)
        val glass = Size(w * 0.935f, h * 0.905f)
        val corner = Offset(at.x + (w - glass.width) / 2, at.y + (h - glass.height) / 2 + h * 0.016f)
        val oval = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(corner, glass), CornerRadius(glass.height * 0.47f))) }
        val hub = Offset(at.x + w / 2, at.y + h * Hub)
        val rx = w * 0.39f
        val ry = h * 0.525f
        fun on(bearing: Float, f: Float): Offset {
            val a = Math.toRadians(bearing.toDouble())
            return Offset(hub.x + rx * f * kotlin.math.cos(a).toFloat(), hub.y + ry * f * kotlin.math.sin(a).toFloat())
        }
        // the light it throws on the veneer
        drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = (lamp - 0.5f) * (0.34f + 0.16f * breath)), Color.Transparent), center, w * 0.68f), w * 0.68f, blendMode = BlendMode.Plus)
        cast(art.dial, at, Size(w, h), 10.dp.toPx())
        clipPath(oval) {
            cover(art.card, corner, glass)
            // unlit, the card sits in shadow; lit, a bulb glows warm behind its middle
            drawRect(Color(0xFF2A1202).copy(alpha = 0.55f * (1f - lamp)), corner, glass)
            val bulb = Offset(hub.x, hub.y - h * 0.1f)
            drawCircle(Brush.radialGradient(0f to Color(0xFFFFF0B8).copy(alpha = lamp * (0.75f + 0.25f * breath)), 0.35f to Color(0xFFFFB347).copy(alpha = lamp * 0.45f), 1f to Color.Transparent, center = bulb, radius = w * 0.5f), w * 0.5f, bulb)
            drawRect(Brush.radialGradient(0.5f to Color.Transparent, 0.82f to Color(0xFF7A3D0A).copy(alpha = 0.45f), 1f to Color(0xFF2E1200).copy(alpha = 0.85f), center = bulb, radius = w * 0.56f), corner, glass)

            val ink = Color(0xFF3A2008)
            val hair = 1.dp.toPx()
            fun arc(f: Float, width: Float) = drawArc(ink.copy(alpha = 0.8f), 196f, 148f, false, Offset(hub.x - rx * f, hub.y - ry * f), Size(2 * rx * f, 2 * ry * f), style = Stroke(width))
            arc(1f, hair); arc(0.9f, hair); arc(0.42f, hair)
            // a tick every 20 kHz, so the needle can be read against them: longer at each hundred, heaviest at a number
            for (kHz in DialMarks.first()..DialMarks.last() step 20) {
                val b = bearingOf(kHz.toFloat())
                val major = kHz in DialMarks
                val long = major || kHz % 100 == 0
                drawLine(ink.copy(alpha = 0.8f), on(b, if (long) 0.87f else 0.9f), on(b, 1f), if (major) hair * 1.8f else hair * 0.7f)
            }
            // lettering sized in pixels of the card, centred a little above [where]'s baseline as print sits
            fun text(words: String, where: Offset, tall: Float, color: Color = ink, family: FontFamily = serif, spacing: Float = 0f) {
                val bold = if (family == serif) FontWeight.Bold else FontWeight.Normal
                val laid = measurer.measure(words, TextStyle(color = color, fontFamily = family, fontWeight = bold, fontSize = tall.toSp(), letterSpacing = (tall * spacing).toSp()))
                drawText(laid, topLeft = Offset(where.x - laid.size.width / 2f, where.y + tall * 0.35f - laid.firstBaseline))
            }
            val figures = h * 0.043f
            DialMarks.forEach { text("$it", on(bearingOf(it.toFloat()), 1.11f), figures) }
            text("kHz", on(270f, 1.11f), figures * 0.9f, spacing = 0.1f)
            val names = minOf(h * 0.052f, w * 0.037f)
            Stations.forEachIndexed { i, (_, name) ->
                val color = if (i == station) Color(0xFF9A1C08) else ink
                val bearing = bearingOf(Frequencies[i].toFloat())
                // a red pip on the scale where the station comes in, and its name and number beneath
                drawCircle(Needle, w * 0.007f, on(bearing, 0.95f))
                val where = on(bearing, 0.66f)
                (name.uppercase().split(" ") + "${Frequencies[i]}").forEachIndexed { line, word ->
                    text(word, where + Offset(0f, (line - 0.9f) * names * 1.08f), names, color)
                }
            }
            text("Cinder&Cream", Offset(hub.x, at.y + h * 0.815f), h * 0.105f, family = script)
            text("LOFI \u00B7 CAF\u00C9 \u00B7 JAZZ", Offset(hub.x, at.y + h * 0.885f), h * 0.032f, spacing = 0.3f)

            val tip = on(needle, 0.97f)
            val shade = Offset(w * 0.012f, h * 0.018f)
            drawLine(Color.Black.copy(alpha = 0.25f), hub + shade, tip + shade, 2.5.dp.toPx(), StrokeCap.Round)
            drawLine(Needle, hub - (tip - hub) * 0.14f, tip, 2.2.dp.toPx(), StrokeCap.Round)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9AE), Color(0xFFA87426), Color(0xFF3E2607)), hub - Offset(w * 0.01f, w * 0.01f), w * 0.05f), w * 0.036f, hub)
            drawCircle(Color(0xFF2A1804), w * 0.008f, hub)
            drawRect(Glass, corner, glass)
            // the domed pane catches the window across its upper left
            drawOval(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), corner.y, corner.y + glass.height * 0.55f),
                Offset(corner.x + glass.width * 0.06f, corner.y + glass.height * 0.03f), Size(glass.width * 0.6f, glass.height * 0.5f),
            )
        }
        picture(art.dial, at, Size(w, h))
    }
}

private const val DialShape = 998f / 703f
private const val Hub = 0.70f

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
            picture(art.grille, at + Offset.Zero, box)
            bezel(art, corner)
        },
        Alignment.BottomCenter,
    ) {
        Box(
            Modifier.padding(bottom = maxHeight * 0.07f).fillMaxWidth(0.8f).aspectRatio(936f / 260f)
                .drawBehind { picture(art.plate, Offset.Zero, size) },
            Alignment.Center,
        ) {
            // shared out by height as well as width, so the lettering never climbs off the plate
            Column(Modifier.fillMaxWidth(0.78f).fillMaxHeight(0.84f), horizontalAlignment = Alignment.CenterHorizontally) {
                Label(if (Radio.playing) "NOW PLAYING" else "THE SET IS RESTING", 10.sp, Ink.copy(alpha = 0.75f), Modifier.weight(0.34f), spacing = 1.5.sp)
                Label(Radio.record.ifEmpty { "Press play" }, 24.sp, Ink, Modifier.weight(0.66f), family = yellowtail(), bold = false)
            }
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
    val hands = rememberHands()
    var now by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Radio.playing, Radio.sleepAt) {
        while (Radio.sleepAt != 0L) {
            now = now()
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
        Key(art, if (Radio.playing) "Pause" else "Play", Radio.playing) { hands.key(); send(TOGGLE) }
        Key(art, "Next", false) { hands.key(); send(NEXT) }
        Key(art, if (left == 0L) "Sleep" else "%d:%02d".format(left / 60_000, left / 1000 % 60), Radio.sleepAt != 0L) { hands.key(); Radio.nextSleep() }
    }
}

@Composable
private fun RowScope.Key(art: Art, label: String, latched: Boolean, onClick: () -> Unit) {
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
        Label(
            label, 25.sp, if (latched) Needle else Ink, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), family = yellowtail(), bold = false,
            shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.6f), Offset(0f, 2f), 0f),
        )
    }
}

private class Setting(val label: String, val value: Float, val set: (Float) -> Tone)

/**
 * The slide levers, big enough for a thumb. A narrow set shows one bank at a time (the music's tone, or the
 * room around it, with volume always to hand); a wide one has room for all seven.
 */
@Composable
private fun Console(art: Art, wide: Boolean, modifier: Modifier) {
    val hands = rememberHands()
    val t = Radio.tone
    var room by rememberSaveable { mutableStateOf(false) }
    val volume = Setting("Volume", t.volume) { Radio.tone.copy(volume = it) }
    val tone = listOf(
        Setting("Bass", t.bass) { Radio.tone.copy(bass = it) },
        Setting("Treble", t.treble) { Radio.tone.copy(treble = it) },
        Setting("Warmth", t.warmth) { Radio.tone.copy(warmth = it) },
    )
    val around = listOf(
        Setting("Rain", t.rain) { Radio.tone.copy(rain = it) },
        Setting("Crackle", t.crackle) { Radio.tone.copy(crackle = it) },
        Setting("Caf\u00E9", t.cafe) { Radio.tone.copy(cafe = it) },
    )
    BoxWithConstraints(modifier) {
    val low = maxHeight < 240.dp
    Column(
        Modifier.fillMaxSize().drawBehind {
            val corner = min(size.height * 0.2f, 26.dp.toPx())
            recess(corner, 6.dp.toPx())
            drawRoundRect(Color(0xF2140904), cornerRadius = CornerRadius(corner))
            bezel(art, corner)
        }.padding(horizontal = 8.dp, vertical = if (low) 9.dp else 12.dp),
        Arrangement.spacedBy(if (low) 3.dp else 6.dp),
    ) {
        if (!wide) Row(Modifier.fillMaxWidth().height(if (low) 30.dp else 38.dp), Arrangement.spacedBy(3.dp)) {
            Tab(art, "Sound", !room) { if (room) { hands.key(); room = false } }
            Tab(art, "Room", room) { if (!room) { hands.key(); room = true } }
        }
        Row(Modifier.fillMaxWidth().weight(1f)) {
            val shown = listOf(volume) + if (wide) tone + around else if (room) around else tone
            for (k in shown) key(k.label) {
                Lever(art, k.label, k.value, { Radio.tone = k.set(it) }, { hands.knob() }, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
    }
}

/** One of the two keys that choose which bank the levers work. */
@Composable
private fun RowScope.Tab(art: Art, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f).fillMaxHeight()
            .selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick)
            .drawBehind { nine(if (on) art.keyDown else art.key, 70, minOf(size.height * 0.3f, 16.dp.toPx())) },
        Alignment.Center,
    ) { Label(label, 19.sp, if (on) Needle else Ink, Modifier.padding(horizontal = 10.dp), family = yellowtail(), bold = false) }
}

/** A brass lever in a slot. Drag it, or tap the slot to send it there; the whole column answers. */
@Composable
private fun Lever(art: Art, label: String, value: Float, onMove: (Float) -> Unit, onDetent: () -> Unit, modifier: Modifier) {
    val now by rememberUpdatedState(value)
    val move by rememberUpdatedState(onMove)
    val click by rememberUpdatedState(onDetent)
    Column(
        modifier.semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
            setProgress { move(it.coerceIn(0f, 1f)); true }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier.fillMaxWidth().weight(1f)
                .pointerInput(Unit) {
                    detectTapGestures {
                        val grip = leverSize(size.width.toFloat(), size.height.toFloat(), 46.dp.toPx(), art)
                        click(); move((1f - (it.y - grip.height / 2) / (size.height - grip.height)).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    var v = 0f
                    detectVerticalDragGestures(onDragStart = { v = now }) { change, dy ->
                        change.consume()
                        val before = (v * 20).toInt()
                        // the lever stays under the finger
                        val travel = size.height - leverSize(size.width.toFloat(), size.height.toFloat(), 46.dp.toPx(), art).height
                        v = (v - dy / travel).coerceIn(0f, 1f)
                        if ((v * 20).toInt() != before) click()
                        move(v)
                    }
                },
        ) {
            val grip = leverSize(size.width, size.height, 46.dp.toPx(), art)
            val top = grip.height / 2
            val travel = size.height - grip.height
            val x = center.x
            val y = top + travel * (1f - value)
            val slot = 5.dp.toPx()
            val round = CornerRadius(slot / 2)
            for (i in 0..10) {
                val ty = top + travel * i / 10
                val half = if (i % 5 == 0) grip.width * 0.42f else grip.width * 0.3f
                drawLine(Cream.copy(alpha = 0.3f), Offset(x - half, ty), Offset(x + half, ty), 1.dp.toPx())
            }
            drawRoundRect(Color(0xFF070301), Offset(x - slot / 2, top - slot / 2), Size(slot, travel + slot), round)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD58A), Color(0xFFE8801E)), y, top + travel), Offset(x - slot / 4, y), Size(slot / 2, top + travel - y), round)
            val shadow = Offset(x, y + grip.height * 0.22f)
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), shadow, grip.width * 0.6f), shadow - Offset(grip.width * 0.6f, grip.height * 0.6f), Size(grip.width * 1.2f, grip.height * 1.2f))
            picture(art.lever, Offset(x - grip.width / 2, y - grip.height / 2), grip)
        }
        Label(label, 17.sp, BrassLight, Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp), family = yellowtail(), bold = false, shadow = Shadow(Color.Black, Offset(0f, 2f), 3f))
    }
}

private fun leverSize(column: Float, height: Float, most: Float, art: Art): Size {
    val w = minOf(column * 0.6f, most, height * 0.3f)
    return Size(w, w * art.lever.height / art.lever.width)
}
