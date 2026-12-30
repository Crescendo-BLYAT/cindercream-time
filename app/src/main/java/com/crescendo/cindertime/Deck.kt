package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

// The face of the radio: the approved render (tools/radio) with the parts that move laid back on it.

/** What is beyond the cabinet, where the screen is a different shape from it. */
private val Beyond = Color(0xFF0B0705)
private val InkRed = Color(0xFF7E2318)
private val Ink = Color(0xFF301E0F)
private val Engrave = Color(0xFF33200E)

// held outside the screen, so turning the set keeps the chosen bank of levers
private var room by mutableStateOf(false)

private class Pictures(
    val plate: ImageBitmap, val down: List<ImageBitmap>, val tabDown: List<ImageBitmap>, val faces: List<ImageBitmap>,
    val glass: ImageBitmap, val cold: ImageBitmap, val room: ImageBitmap?, val needle: ImageBitmap, val hub: ImageBitmap, val caps: List<ImageBitmap>,
)

@Composable
private fun pictures(plate: Plate): Pictures {
    val p = plate.name
    val still = loadPicture("${p}_plate")
    val down = List(3) { loadPicture("${p}_down_key$it") }
    val tabs = List(plate.tabs.size) { loadPicture("${p}_down_tab$it") }
    val faces = List(5) { loadPicture("${p}_face$it") }
    val glass = loadPicture("${p}_glass")
    val cold = loadPicture("${p}_cold")
    val bank = if (plate.panel != null) loadPicture("${p}_room") else null
    val needle = loadPicture("${p}_needle")
    val hub = loadPicture("${p}_hub")
    val caps = List(plate.capAt.size) { loadPicture("${p}_cap$it") }
    return remember(p) { Pictures(still, down, tabs, faces, glass, cold, bank, needle, hub, caps) }
}

/** The degrees, clockwise from three o'clock, of [at] seen from the needle's hub. */
private fun Plate.bearing(at: Offset) = (atan2(at.y - hub.y, at.x - hub.x) * 180 / Math.PI).toFloat()

/** A lever: which bank's cap it carries and what it sets. */
private class Lever(val label: String, val place: Int, val cap: Int, val value: Float, val set: (Float) -> Tone)

@Composable
private fun levers(plate: Plate): List<Lever> {
    val t = Radio.tone
    val volume = { place: Int, cap: Int -> Lever("Volume", place, cap, t.volume) { Radio.tone.copy(volume = it) } }
    val bass = { place: Int -> Lever("Bass", place, place, t.bass) { Radio.tone.copy(bass = it) } }
    val treble = { place: Int -> Lever("Treble", place, place, t.treble) { Radio.tone.copy(treble = it) } }
    val warmth = { place: Int -> Lever("Warmth", place, place, t.warmth) { Radio.tone.copy(warmth = it) } }
    val rain = { place: Int, cap: Int -> Lever("Rain", place, cap, t.rain) { Radio.tone.copy(rain = it) } }
    val crackle = { place: Int, cap: Int -> Lever("Crackle", place, cap, t.crackle) { Radio.tone.copy(crackle = it) } }
    val cafe = { place: Int, cap: Int -> Lever("Caf\u00E9", place, cap, t.cafe) { Radio.tone.copy(cafe = it) } }
    return when {
        plate.panel == null -> listOf(volume(0, 0), bass(1), treble(2), warmth(3), rain(4, 4), crackle(5, 5), cafe(6, 6))
        // the phone shows a bank at a time; each has its own volume: Sound's is the music, Room's everything around it
        room -> listOf(Lever("Room volume", 0, 4, t.room) { Radio.tone.copy(room = it) }, rain(1, 5), crackle(2, 6), cafe(3, 7))
        else -> listOf(volume(0, 0), bass(1), treble(2), warmth(3))
    }
}

/** The dial's lamp is never quite steady: a slow waver, and now and then a brief dip. */
@Composable
private fun flicker(): Float {
    var lamp by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Radio.playing) {
        lamp = 1f
        while (Radio.playing) {
            if (Random.nextInt(24) == 0) {
                lamp = 0.35f + Random.nextFloat() * 0.3f
                delay(60L + Random.nextInt(70))
            }
            lamp = 0.75f + Random.nextFloat() * 0.25f
            delay(90L + Random.nextInt(220))
        }
    }
    return lamp
}

/** Where [plate] lies on a screen of [wide] by [tall] pixels: its picture's corner, and how much it is enlarged. */
class Lay(plate: Plate, wide: Float, tall: Float) {
    private val seen = plate.visible
    // never stretched: what is left over shows the wood behind
    private val fit = minOf(wide / seen.width, tall / seen.height)
    val sx = fit
    val sy = fit
    val origin = Offset((wide - seen.width * sx) / 2 - seen.left * sx, (tall - seen.height * sy) / 2 - seen.top * sy)
    /** The whole cabinet on the screen. */
    val set get() = on(seen)
    fun on(p: Offset) = Offset(origin.x + p.x * sx, origin.y + p.y * sy)
    fun on(r: Rect) = Rect(on(r.topLeft), on(r.bottomRight))
}

/** The wall of walnut the set stands against. It reaches past [safe] behind the system's bars, and darkens towards the edge. */
@Composable
private fun Wall(set: Rect, safe: WindowInsets) {
    val wood = loadPicture("walnut")
    val turned = LocalLayoutDirection.current
    Canvas(Modifier.fillMaxSize()) {
        val all = Rect(-safe.getLeft(this, turned).toFloat(), -safe.getTop(this).toFloat(), size.width + safe.getRight(this, turned), size.height + safe.getBottom(this))
        val side = maxOf(all.width, all.height)
        val short = minOf(all.width, all.height)
        clipRect(all.left, all.top, all.right, all.bottom) {
            patch(wood, Rect(all.center - Offset(side / 2, side / 2), Size(side, side)))
            // a narrow strip only dims, a wide one is dark by the edge
            fun shade(room: Float, from: Offset, to: Offset, box: Rect) {
                if (room < 1f) return
                val deep = 0.55f + 0.38f * ((room / short - 0.03f) / 0.17f).coerceIn(0f, 1f)
                val steps = Array(6) { i -> (i / 5f) to Color.Black.copy(alpha = deep * (i / 5f).pow(1.15f)) }
                drawRect(Brush.linearGradient(*steps, start = from, end = to), box.topLeft, box.size)
            }
            shade(set.left - all.left, Offset(set.left, 0f), Offset(all.left, 0f), Rect(all.left, all.top, set.left, all.bottom))
            shade(all.right - set.right, Offset(set.right, 0f), Offset(all.right, 0f), Rect(set.right, all.top, all.right, all.bottom))
            shade(set.top - all.top, Offset(0f, set.top), Offset(0f, all.top), Rect(all.left, all.top, all.right, set.top))
            shade(all.bottom - set.bottom, Offset(0f, set.bottom), Offset(0f, all.bottom), Rect(all.left, set.bottom, all.right, all.bottom))
            // the shadow of the cabinet on it
            for (i in 1..7) {
                val out = short * 0.0028f * i
                drawRoundRect(Color.Black.copy(alpha = 0.085f), set.topLeft - Offset(out, out), Size(set.width + out * 2, set.height + out * 2), CornerRadius(out))
            }
        }
    }
}

/**
 * The whole set on one screen. It never scrolls. [sign] is a picture hung under the title of the wide cabinet, and what
 * it says. A [handheld] set is a phone, which has the upright cabinet whatever the shape of its window.
 */
@Composable
fun Deck(onAbout: () -> Unit, send: (String) -> Unit, brew: Brew, sign: Pair<ImageBitmap, String>? = null, handheld: Boolean = false) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Beyond).windowInsetsPadding(WindowInsets.safeDrawing)) {
        // a phone has its own upright cabinet; a tablet and a computer share the wide one, unless their window is narrow
        val plate = if (handheld || maxHeight > maxWidth * 1.2f) Plates.Phone else Plates.Desk
        val lay = Lay(plate, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        Wall(lay.set, WindowInsets.safeDrawing)
        Face(plate, onAbout, send, lay, brew, sign.takeIf { plate.panel == null })
    }
}

@Composable
private fun Face(plate: Plate, onAbout: () -> Unit, send: (String) -> Unit, lay: Lay, brew: Brew, sign: Pair<ImageBitmap, String>?) {
    val origin = lay.origin
    val sx = lay.sx
    val sy = lay.sy
    val art = pictures(plate)
    val hands = rememberHands()
    val script = yellowtail()
    val words = rememberTextMeasurer(16)
    val density = LocalDensity.current
    val station = Radio.station
    val dots = remember(plate) { plate.dots.map { plate.bearing(it) } }
    // under a finger the needle goes where it is put; let go, it swings home to the station
    val needle by animateFloatAsState(
        Radio.needle ?: dots[station],
        if (Radio.needle != null) spring(stiffness = 2000f) else spring(dampingRatio = 0.55f, stiffness = 70f), label = "needle",
    )
    val lit by animateFloatAsState(if (Radio.playing) 1f else 0f, spring(stiffness = 9f), label = "lamp")
    val wavering = flicker()
    val waver by animateFloatAsState(wavering, spring(stiffness = 900f), label = "waver")
    val warm by animateFloatAsState(if (Radio.playing) 1f else 0f, spring(stiffness = 3f), label = "warm up")
    val loud by animateFloatAsState((Radio.levels.all * 6f).coerceIn(0f, 1f), spring(stiffness = 70f), label = "glow")

    var now by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Radio.playing, Radio.sleepAt) {
        while (Radio.sleepAt != 0L) {
            now = now()
            // a timer that runs out while the set is paused has nothing left to stop
            if (!Radio.playing && now >= Radio.sleepAt) Radio.clearSleep()
            delay(500)
        }
    }
    val left = if (Radio.sleepAt == 0L) 0L else (Radio.sleepAt - now).coerceAtLeast(0)
    val keyNames = listOf(if (Radio.playing) "Pause" else "Play", "Next", if (left == 0L) "Sleep" else "%d:%02d".format(left / 60_000, left / 1000 % 60))
    val latched = listOf(Radio.playing, false, Radio.sleepAt != 0L)
    val touches = remember { List(3) { MutableInteractionSource() } }
    val pressed = List(3) { touches[it].collectIsPressedAsState().value }
    val sliders = levers(plate)

    Canvas(Modifier.fillMaxSize()) {
        withTransform({ translate(origin.x, origin.y); scale(sx, sy, Offset.Zero) }) {
            val seen = plate.visible
            clipRect(seen.left, seen.top, seen.right, seen.bottom) {
                drawImage(art.plate)
                if (room && plate.panel != null) art.room?.let { patch(it, plate.panel) }

                for (i in 0..2) {
                    val down = latched[i] || pressed[i]
                    if (down) patch(art.down[i], plate.keys[i])
                    lettering(words, script, keyNames[i], if (latched[i]) InkRed else Ink, if (down) plate.keyDown[i] else plate.keyUp[i], 46.5f * if (plate.panel != null) 1.13f else 1f, plate.keys[i].width * 0.7f)
                }
                for (i in plate.tabs.indices) {
                    val down = (i == 1) == room
                    if (down) patch(art.tabDown[i], plate.tabs[i])
                    lettering(words, script, if (i == 0) "Sound" else "Room", if (down) InkRed else Ink, if (down) plate.tabDown[i] else plate.tabUp[i], 46.5f, plate.tabs[i].width * 0.7f)
                }

                // the dial: the chosen station's name in red, under a lamp that wavers
                patch(art.faces[station], plate.dial)
                // the glass is a rounded pane, 590 by 403 in the bezel's 635 by 448
                val pane = Size(plate.dial.width * 590f / 635f, plate.dial.height * 403f / 448f)
                val corner = plate.dial.center - Offset(pane.width / 2, pane.height / 2)
                val dim = (1f - lit) * 0.30f + lit * (1f - waver) * 0.22f
                if (dim > 0.004f) drawRoundRect(Color.Black.copy(alpha = dim), corner, pane, CornerRadius(pane.height * 0.47f))
                if (lit > 0.01f) {
                    val name = plate.names[station]
                    val reach = plate.dial.width * 0.11f
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF4A1C).copy(alpha = 0.16f * lit * waver), Color.Transparent), name, reach), reach, name, blendMode = BlendMode.Plus)
                    val bulb = plate.hub + Offset(0f, plate.dial.height * 0.04f)
                    val spread = plate.dial.width * 0.3f
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8418).copy(alpha = (0.05f + 0.07f * loud) * lit * waver), Color.Transparent), bulb, spread), spread, bulb, blendMode = BlendMode.Plus)
                    // the lamp itself sits low behind the card, under the needle's hub
                    val lamp = plate.hub + Offset(0f, plate.dial.height * 0.215f)
                    val across = plate.dial.width * 0.2f
                    val burn = lit * waver
                    withTransform({ scale(1f, 0.66f, lamp) }) {
                        drawCircle(Brush.radialGradient(0f to Color(0xFFFF5A1E).copy(alpha = 0.70f * burn), 0.4f to Color(0xFFFF5A1E).copy(alpha = 0.46f * burn), 0.72f to Color(0xFFFF6420).copy(alpha = 0.18f * burn), 1f to Color(0x00FF6420), center = lamp, radius = across), across, lamp, blendMode = BlendMode.Overlay)
                        drawCircle(Brush.radialGradient(0f to Color(0xFFFF6252).copy(alpha = 0.40f * burn), 1f to Color(0x00FF6252), center = lamp, radius = across), across, lamp, blendMode = BlendMode.Screen)
                        drawCircle(Brush.radialGradient(0f to Color(0xFFFFB45A).copy(alpha = 0.22f * burn), 1f to Color(0x00FFB45A), center = lamp, radius = across * 0.55f), across * 0.55f, lamp, blendMode = BlendMode.Screen)
                    }
                }
                // the needle, with its shadow on the card under it
                val turn = needle - dots[3]
                for (shadow in listOf(true, false)) {
                    val drop = if (shadow) Offset(5f, 8f) else Offset.Zero
                    rotate(turn, plate.hub + drop) {
                        drawImage(art.needle, plate.needleAt + drop, alpha = if (shadow) 0.32f else 1f, colorFilter = if (shadow) ColorFilter.tint(Color.Black) else null)
                    }
                }
                drawImage(art.hub, plate.hubAt)
                patch(art.glass, plate.dial)

                // the valve cools when the set is quiet and breathes with the music with a soft diffused amber glow
                val heat = warm * (0.72f + 0.28f * loud)
                if (heat < 0.995f) patch(art.cold, plate.tube, alpha = 1f - heat)
                if (warm > 0.01f) {
                    val tw = plate.tube.width
                    val th = plate.tube.height
                    val tc = plate.tube.center
                    val breath = warm * (0.76f + 0.24f * loud)
                    // gentle ambient amber wash across the smoked-brass alcove
                    val wash = Offset(tc.x, tc.y + th * 0.028f)
                    val washR = tw * 0.42f
                    withTransform({ scale(1f, 1.36f, wash) }) {
                        drawCircle(
                            Brush.radialGradient(
                                0f to Color(0xFFE86A1A).copy(alpha = 0.15f * breath),
                                0.55f to Color(0xFFD65412).copy(alpha = 0.07f * breath),
                                1f to Color.Transparent,
                                center = wash,
                                radius = washR,
                            ),
                            washR, wash, blendMode = BlendMode.Screen,
                        )
                    }
                    // soft warm orange diffusion inside the glass envelope
                    val glassGlow = Offset(tc.x, tc.y + th * 0.012f)
                    val glassR = tw * 0.25f
                    withTransform({ scale(1f, 1.38f, glassGlow) }) {
                        drawCircle(
                            Brush.radialGradient(
                                0f to Color(0xFFF57E22).copy(alpha = 0.20f * breath),
                                0.55f to Color(0xFFE86216).copy(alpha = 0.08f * breath),
                                1f to Color.Transparent,
                                center = glassGlow,
                                radius = glassR,
                            ),
                            glassR, glassGlow, blendMode = BlendMode.Screen,
                        )
                    }
                    // restrained filament halo (warm amber, not blown-out white)
                    val core = Offset(tc.x, tc.y - th * 0.013f)
                    val haloR = tw * 0.12f
                    drawCircle(
                        Brush.radialGradient(
                            0f to Color(0xFFFFC875).copy(alpha = 0.22f * breath),
                            0.38f to Color(0xFFFF9133).copy(alpha = 0.18f * breath),
                            1f to Color.Transparent,
                            center = core,
                            radius = haloR,
                        ),
                        haloR, core, blendMode = BlendMode.Plus,
                    )
                    // faint warm bounce down onto the ceramic base and pins
                    val bounce = Offset(tc.x, tc.y + th * 0.18f)
                    val bounceR = tw * 0.20f
                    withTransform({ scale(1f, 0.78f, bounce) }) {
                        drawCircle(
                            Brush.radialGradient(
                                0f to Color(0xFFE06E20).copy(alpha = 0.10f * breath),
                                1f to Color.Transparent,
                                center = bounce,
                                radius = bounceR,
                            ),
                            bounceR, bounce, blendMode = BlendMode.Screen,
                        )
                    }
                }

                // hung 1542, 230 in a picture of 2200, where it was drawn
                sign?.let { (picture, _) -> plaque(picture, Rect(Offset(1402f, 209f), Size(picture.width / 1.1f, picture.height / 1.1f))) }

                lettering(words, script, Radio.record.ifEmpty { "Press play" }, Engrave, plate.title - Offset(0f, plate.titleSize * 0.07f), plate.titleSize * 0.77f, plate.titleWidth * 0.78f)

                for (lever in sliders) {
                    val at = plate.none[lever.place] + (plate.full[lever.place] - plate.none[lever.place]) * lever.value.coerceIn(0f, 1f)
                    val wideness = (plate.capHome[1].x - plate.capHome[0].x) / 250f
                    drawLine(Color(0x55FF8A2A), at, plate.slotBottom[lever.place] - Offset(0f, 8f), 11f * wideness, StrokeCap.Round)
                    drawLine(Color(0xFFFFB04A), at, plate.slotBottom[lever.place] - Offset(0f, 8f), 4f * wideness, StrokeCap.Round)
                    val moved = plate.capAt[lever.cap] + (at - plate.capHome[lever.cap])
                    drawImage(art.caps[lever.cap], moved + Offset(4f, 9f), alpha = 0.34f, colorFilter = ColorFilter.tint(Color.Black))
                    drawImage(art.caps[lever.cap], moved)
                }
            }
        }
    }

    Flask(plate, lay, brew)

    // what can be touched, laid over the picture
    fun on(r: Rect) = lay.on(r)
    val keyDoes = listOf({ send(TOGGLE) }, { send(NEXT) }, { Radio.nextSleep() })
    for (i in 0..2) Box(
        Modifier.at(on(plate.keys[i]), density)
            .clickable(touches[i], null, role = Role.Button) { hands.key(); keyDoes[i]() }
            .semantics { contentDescription = keyNames[i]; selected = latched[i] },
    )
    for (i in plate.tabs.indices) Box(
        Modifier.at(on(plate.tabs[i]), density)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { if (room != (i == 1)) { hands.key(); room = i == 1 } }
            .semantics { contentDescription = if (i == 0) "Sound levers" else "Room levers"; selected = (i == 1) == room },
    )
    val told = listOfNotNull(
        "About Cinder&Cream Time",
        sign?.second ?: when (brew) {
            Brew.AWAY -> null
            Brew.RESTING -> "Your computer is on, but not brewing"
            Brew.BREWING -> "Your computer is brewing"
        },
    ).joinToString(". ")
    val flask = Rect(plate.flask.x - 70f, plate.flask.y - 100f, plate.flask.x + 70f, plate.flask.y + 100f)
    Box(
        Modifier.at(on(flask), density)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "About this app", onClick = onAbout)
            .semantics { contentDescription = told },
    )
    Tuner(plate, on(plate.dial), dots, send)
    for (lever in sliders) {
        val across = if (plate.panel != null) 210f else 220f
        val box = Rect(plate.full[lever.place].x - across / 2, plate.slotTop[lever.place].y - 20f, plate.full[lever.place].x + across / 2, plate.slotBottom[lever.place].y + 100f)
        androidx.compose.runtime.key(plate.name, lever.label) {
            Slide(lever, on(box), origin.y + plate.full[lever.place].y * sy, origin.y + plate.none[lever.place].y * sy) { Radio.tone = it }
        }
    }
}

/** Places a part's touch area, given in pixels. */
private fun Modifier.at(r: Rect, density: androidx.compose.ui.unit.Density) = with(density) {
    offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }.requiredSize(r.width.toDp(), r.height.toDp())
}

/** A plate screwed to the wood, with the shadow it throws. */
private fun DrawScope.plaque(image: ImageBitmap, box: Rect) {
    for (i in 1..4) drawRoundRect(Color(0xFF140800).copy(alpha = 0.16f), box.topLeft + Offset(3f - i, 5f - i), Size(box.width + i * 2f, box.height + i * 2f), CornerRadius(10f + i))
    patch(image, box)
}

/** Lights the title's flask, or leaves it dark; its steam rises only while there is a brew on. */
@Composable
private fun Flask(plate: Plate, lay: Lay, brew: Brew) {
    val glow by animateFloatAsState(if (brew == Brew.AWAY) 0f else 1f, spring(stiffness = 12f), label = "flask")
    val steam by animateFloatAsState(if (brew == Brew.BREWING) 1f else 0f, spring(stiffness = 12f), label = "steam")
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(brew) { while (brew == Brew.BREWING) { time = (time + 0.05f) % 3600f; delay(50) } }
    val upright = plate.panel != null
    Canvas(Modifier.fillMaxSize()) {
        withTransform({ translate(lay.origin.x, lay.origin.y); scale(lay.sx, lay.sy, Offset.Zero) }) {
            val at = plate.flask
            if (glow < 0.995f) {
                val r = if (upright) 84f else 105f
                val dark = 1f - glow
                withTransform({ scale(if (upright) 0.62f else 1f, 1f, at) }) {
                    drawCircle(Brush.radialGradient(0f to Color(0xFF140A04).copy(alpha = 0.75f * dark), 0.65f to Color(0xFF140A04).copy(alpha = 0.58f * dark), 1f to Color(0x00140A04), center = at, radius = r), r, at)
                }
            }
            if (glow > 0.005f) {
                val r = if (upright) 98f else 140f
                drawCircle(Brush.radialGradient(0f to Color(0xFFFF9A30).copy(alpha = 0.6f * glow), 0.52f to Color(0xFFFF7A18).copy(alpha = 0.28f * glow), 1f to Color(0x00FF7A18), center = at, radius = r), r, at, blendMode = BlendMode.Plus)
            }
            if (steam > 0.01f) {
                // each wisp climbs from the flask's mouth, sways, and thins out before the frame above
                val foot = if (upright) 56f else 70f
                val climb = if (upright) 26f else 28f
                val tall = if (upright) 20f else 24f
                for (i in 0..2) {
                    val x = at.x + (if (upright) listOf(-24f, 4f, 28f) else listOf(-34f, 6f, 40f))[i]
                    val age = (time / 2.6f + i * 0.37f) % 1f
                    val y = at.y - foot - age * climb
                    val lean = (if (i == 1) 1f else -1f) * (1f + 0.35f * sin(time * 1.7f + i))
                    val wisp = Path().apply {
                        moveTo(x, y)
                        cubicTo(x - 9f * lean, y - tall * 0.33f, x + 10f * lean, y - tall * 0.67f, x + 2f * lean, y - tall)
                    }
                    val seen = steam * sin(age * Math.PI.toFloat())
                    val thick = if (upright) 3.6f else 5f
                    drawPath(wisp, Color(0xFFFFF3DC).copy(alpha = 0.33f * seen), style = Stroke(thick * 2.5f, cap = StrokeCap.Round))
                    drawPath(wisp, Color(0xFFFFF3DC).copy(alpha = 0.88f * seen), style = Stroke(thick, cap = StrokeCap.Round))
                }
            }
        }
    }
}

private fun DrawScope.patch(image: ImageBitmap, box: Rect, alpha: Float = 1f) = drawImage(
    image, dstOffset = IntOffset(box.left.roundToInt(), box.top.roundToInt()), dstSize = IntSize(box.width.roundToInt(), box.height.roundToInt()), alpha = alpha,
)

/** Script lettering of [size] picture pixels, its capitals centred on [at], shrunk if it would pass [most]. */
private fun DrawScope.lettering(words: TextMeasurer, family: FontFamily, text: String, color: Color, at: Offset, size: Float, most: Float) {
    // measured at a fixed size and scaled, so it looks the same whatever the screen's density and text size
    val laid = words.measure(text, TextStyle(color = color, fontFamily = family, fontSize = (100f / (density * fontScale)).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }), softWrap = false, maxLines = 1)
    val k = minOf(size * 1.02f / 100f, most / laid.size.width)
    withTransform({ translate(at.x, at.y); scale(k, k, Offset.Zero) }) {
        val corner = Offset(-laid.size.width / 2f, 37f - laid.firstBaseline)
        // raised lettering as on the render: a soft edge under it, and a little more body than the typeface has
        // the style is named every time: Android keeps the last one on the laid-out text
        drawText(laid, color.copy(alpha = 0.3f), corner + Offset(2.2f, 3f), drawStyle = Fill)
        drawText(laid, color, corner, drawStyle = Fill)
        drawText(laid, color, corner, drawStyle = Stroke(width = 1.7f, join = StrokeJoin.Round))
    }
}

/** Tap or sweep across the dial to tune. */
@Composable
private fun Tuner(plate: Plate, box: Rect, dots: List<Float>, send: (String) -> Unit) {
    val hands = rememberHands()
    val density = LocalDensity.current
    val pick = { it: Int ->
        if (it != Radio.station) {
            Radio.station = it; Radio.save(); hands.tune()
            if (Radio.playing) send(SHOW)
        }
    }
    // where the hub is within the touch area, and the bearing of a finger seen from it
    val hub = Offset((plate.hub.x - plate.dial.left) / plate.dial.width * box.width, (plate.hub.y - plate.dial.top) / plate.dial.height * box.height)
    val toward by rememberUpdatedState { at: Offset ->
        val degrees = (atan2(at.y - hub.y, at.x - hub.x) * 180 / Math.PI).toFloat()
        val first = dots.min() - 6f
        val last = dots.max() + 6f
        // below the hub, the needle stays at whichever end of the scale is nearer
        if (degrees > 90f) first else degrees.coerceIn(first, last)
    }
    val hold by rememberUpdatedState { bearing: Float ->
        val (near, rush) = reception(bearing, dots)
        Radio.needle = bearing
        Radio.static = rush
        pick(near)
    }
    val letGo = { Radio.needle = null; Radio.static = 0f }
    val station = Radio.station
    Box(
        Modifier.at(box, density)
            .semantics {
                contentDescription = "Station ${Stations[station].second}, ${dialLabel(Frequencies[station])}"
                role = Role.Button
                onClick("Next station") { pick((station + 1) % Stations.size); true }
            }
            .pointerInput(plate.name) { detectTapGestures { pick(reception(toward(it), dots).first) } }
            .pointerInput(plate.name) {
                detectDragGestures(onDragStart = { hold(toward(it)) }, onDragEnd = { letGo() }, onDragCancel = { letGo() }) { change, _ ->
                    change.consume()
                    hold(toward(change.position))
                }
            },
    )
}

/** A lever's column: drag it, or tap the slot to send it there. [full] and [none] are the cap's ends, in screen pixels. */
@Composable
private fun Slide(lever: Lever, box: Rect, full: Float, none: Float, move: (Tone) -> Unit) {
    val hands = rememberHands()
    val density = LocalDensity.current
    val now by rememberUpdatedState(lever)
    val travel by rememberUpdatedState(none - full)
    val end by rememberUpdatedState(none - box.top)
    Box(
        Modifier.at(box, density)
            .semantics {
                contentDescription = lever.label
                progressBarRangeInfo = ProgressBarRangeInfo(lever.value, 0f..1f)
                setProgress { move(now.set(it.coerceIn(0f, 1f))); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { hands.knob(); move(now.set(((end - it.y) / travel).coerceIn(0f, 1f))) }
            }
            .pointerInput(Unit) {
                var v = 0f
                detectVerticalDragGestures(onDragStart = { v = now.value }) { change, dy ->
                    change.consume()
                    val before = (v * 20).toInt()
                    // the lever stays under the finger
                    v = (v - dy / travel).coerceIn(0f, 1f)
                    if ((v * 20).toInt() != before) hands.knob()
                    move(now.set(v))
                }
            },
    )
}
