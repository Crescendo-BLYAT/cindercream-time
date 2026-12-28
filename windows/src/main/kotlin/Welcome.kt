package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The first opening: the music models are fetched, once. */
object Setup {
    enum class State { BREWING, COLD, READY }

    var state by mutableStateOf(State.BREWING)
        private set
    var done by mutableStateOf(0L)
        private set
    var total by mutableStateOf(0L)
        private set
    private var process: Process? = null

    private val files = listOf(
        "model/midi_base.onnx", "model/midi_token.onnx", "checkpoints/acestep-v15-turbo/model.safetensors",
        "checkpoints/vae/diffusion_pytorch_model.safetensors", "checkpoints/Qwen3-Embedding-0.6B/model.safetensors",
    )
    private val script = File(Places.home, "setup/download_models.py")

    private fun complete() = files.all { File(Places.data, it).exists() }

    /** True on an installed copy that does not have its models yet. */
    val needed: Boolean get() = script.exists() && Places.python.exists() && !complete()

    @Synchronized
    fun start() {
        if (process?.isAlive == true) return
        state = State.BREWING
        val started = ProcessBuilder(Places.python.path, "-I", "-u", "-X", "utf8", script.path, Places.data.path)
            .directory(Places.data).redirectErrorStream(true).start()
        process = started
        thread(isDaemon = true) {
            File(Places.data, "setup.log").printWriter().use { log ->
                started.inputStream.bufferedReader().forEachLine { line ->
                    val said = line.split(" ")
                    if (said.size == 3 && said[0] == "PROGRESS") {
                        done = said[1].toLongOrNull() ?: done
                        total = said[2].toLongOrNull() ?: total
                    } else {
                        log.println(line)
                        log.flush()
                    }
                }
            }
            state = if (started.waitFor() == 0 && complete()) State.READY else State.COLD
        }
    }

    @Synchronized
    fun stop() {
        process?.let { p -> p.descendants().forEach { it.destroyForcibly() }; p.destroyForcibly() }
        process = null
    }
}

private val Milk = Color(0xFFF6E7C8)
private val Roast = Color(0xFF3A2008)
private val Gilt = listOf(Color(0xFFFFE6A8), Color(0xFFC08A32), Color(0xFF7A5016), Color(0xFFE2B35A))

@Composable
private fun Words(text: String, size: TextUnit, family: FontFamily = FontFamily.Serif, color: Color = Roast, modifier: Modifier = Modifier.fillMaxWidth()) =
    BasicText(text, modifier, TextStyle(color = color, fontFamily = family, fontSize = size, lineHeight = size * 1.4f, textAlign = TextAlign.Center))

/** A sentence with the flask of the title standing for the button that opens About Me. */
@Composable
private fun WithFlask(build: AnnotatedString.Builder.() -> Unit) {
    val flask = loadPicture("flask")
    BasicText(
        buildAnnotatedString(build), Modifier.fillMaxWidth(), TextStyle(color = Roast, fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 26.sp),
        inlineContent = mapOf("flask" to InlineTextContent(Placeholder(14.sp, 25.sp, PlaceholderVerticalAlign.Center)) {
            Image(flask, "About Me", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }),
    )
}

@Composable
private fun Key(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(Brush.verticalGradient(Gilt)).clickable(role = Role.Button, onClick = onClick).padding(3.dp)
            .clip(CircleShape).background(Color(0xFF4A2A10)).padding(horizontal = 30.dp, vertical = 8.dp),
    ) { Words(text, 24.sp, yellowtail(), Milk, Modifier) }
}

/**
 * A brass dial whose needle hangs on a damped spring: it sways a little to either side of the true figure
 * while the download moves it forward. [part] is 0..1.
 */
@Composable
private fun Gauge(part: Float) {
    val goal by rememberUpdatedState(part.coerceIn(0f, 1f) * 100f)
    var needle by remember { mutableStateOf(part.coerceIn(0f, 1f) * 100f) }
    LaunchedEffect(Unit) {
        var speed = 0f
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else minOf(0.033f, (now - last) / 1e9f)
            last = now
            val t = (now / 1e9 % 1000.0).toFloat()
            val sway = if (goal >= 100f) 0f else 1.5f * sin(t * 2.4f) + 0.7f * sin(t * 5.7f)
            speed += (38f * (goal + sway - needle) - 5.2f * speed) * dt
            needle += speed * dt
        }
    }
    val measure = rememberTextMeasurer()
    val figures = limelight()
    val script = yellowtail()
    Canvas(
        Modifier.width(360.dp).height(215.dp).semantics { contentDescription = "Download progress, ${goal.toInt()} percent" },
    ) {
        val k = size.width / 720f
        val c = Offset(360f * k, 372f * k)
        val r = 300f * k
        fun angle(p: Float) = 201.6f + 136.8f * p / 100f
        fun at(p: Float, radius: Float) = (angle(p) * PI.toFloat() / 180f).let { Offset(c.x + cos(it) * radius, c.y + sin(it) * radius) }
        fun sector(radius: Float) = Path().apply {
            arcTo(Rect(c, radius), 194.4f, 151.2f, true)
            arcTo(Rect(c, 60f * k), 345.6f, -151.2f, false)
            close()
        }
        val rim = Brush.verticalGradient(Gilt, 40f * k, 430f * k)
        drawPath(sector(r + 34f * k), Color(0x44281200), style = Stroke(40f * k, join = StrokeJoin.Round))
        drawPath(sector(r + 34f * k), rim, style = Stroke(26f * k, join = StrokeJoin.Round))
        drawPath(sector(r + 34f * k), Color(0xFF7A5016))
        drawPath(sector(r + 30f * k), Brush.radialGradient(listOf(Color(0xFFFFF6DC), Color(0xFFD9B873)), Offset(c.x, c.y - 120f * k), r + 30f * k))
        fun arc(radius: Float, sweep: Float, color: Color, width: Float) =
            drawArc(color, angle(0f), sweep, false, Offset(c.x - radius, c.y - radius), Size(radius * 2, radius * 2), style = Stroke(width))
        arc(r - 34f * k, 136.8f, Roast, 2f * k)
        arc(r - 22f * k, 136.8f * (needle.coerceIn(0f, 100f) / 100f), Color(0xBF783E14), 22f * k)
        fun words(text: String, centre: Offset, px: Float, family: FontFamily) {
            val laid = measure.measure(text, TextStyle(color = Roast, fontFamily = family, fontSize = (px * k).toSp()))
            drawText(laid, topLeft = Offset(centre.x - laid.size.width / 2f, centre.y - laid.size.height / 2f))
        }
        for (p in 0..100 step 5) {
            val long = p % 25 == 0
            drawLine(Roast, at(p.toFloat(), r - 34f * k), at(p.toFloat(), r - (if (long) 4f else 16f) * k), (if (long) 4f else 1.6f) * k)
            if (long) words("$p", at(p.toFloat(), r - 68f * k), 30f, figures)
        }
        words("Poured", Offset(c.x, c.y - 120f * k), 46f, script)
        rotate(angle(needle), c) {
            drawPath(Path().apply {
                moveTo(c.x - 58f * k, c.y - 7f * k); lineTo(c.x + r - 18f * k, c.y - 1.5f * k)
                lineTo(c.x + r - 18f * k, c.y + 1.5f * k); lineTo(c.x - 58f * k, c.y + 7f * k); close()
            }, Color(0xFF9A1C08))
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9AE), Color(0xFFA87426), Color(0xFF3E2607)), Offset(c.x - 10f * k, c.y - 12f * k), 46f * k), 34f * k, c)
        drawCircle(Color(0xFF2A1804), 7f * k, c)
    }
}

private fun gigabytes(bytes: Long) = String.format(Locale.US, "%.1f", bytes / 1e9)

/** Stands over the whole window and takes every click until the models are here and it has been read. */
@Composable
fun Welcome(
    state: Setup.State = Setup.state, done: Long = Setup.done, total: Long = Setup.total, retry: () -> Unit = Setup::start, enter: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color(0xF2140A03)).focusable()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .padding(20.dp),
        Alignment.Center,
    ) {
        val card = RoundedCornerShape(26.dp)
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxWidth().clip(card).background(Brush.verticalGradient(Gilt)).padding(6.dp).clip(card)
                .background(Brush.radialGradient(listOf(Color(0xFFFFF4DA), Color(0xFFE9D0A0)), radius = 900f)).border(1.dp, Color(0xFF9A6A24), card)
                .verticalScroll(rememberScrollState()).padding(horizontal = 34.dp, vertical = 26.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
        ) {
            Image(loadPicture("flask"), null, Modifier.height(66.dp))
            when (state) {
                Setup.State.BREWING -> {
                    Words("Brewing your first pot", 40.sp, yellowtail())
                    Words("Pull up a chair, friend. We're fetching the house band and their instruments, just this once. Stay online and leave this window open; if you have to slip away, we'll carry on where we left off.", 15.sp)
                    Gauge(if (total > 0) done.toFloat() / total else 0f)
                    Words(
                        if (total > 0) "${gigabytes(done)} of ${gigabytes(total)} GB  \u00B7  ${done * 100 / total}% poured" else "Grinding the beans...",
                        16.sp, limelight(),
                    )
                }
                Setup.State.COLD -> {
                    Words("Oh, the pot went cold", 40.sp, yellowtail())
                    Words("We couldn't finish fetching the music. Check that you're online and have about 10 GB to spare, and we'll carry on right where we stopped.", 15.sp)
                    Key("Warm it up again", retry)
                }
                Setup.State.READY -> {
                    Words("Ready to listen", 44.sp, yellowtail())
                    Words("Your table is set. To bring the music along on your phone:", 15.sp)
                    WithFlask { append("1.  Tap the "); appendInlineContent("flask", "flask"); append(" at the top of the radio to visit About Me.") }
                    WithFlask { append("2.  Press Start, then Pair a phone, and a code appears.") }
                    WithFlask { append("3.  On your phone, tap the "); appendInlineContent("flask", "flask"); append(", press Scan QR code and point it here.") }
                    Words("Fresh records are brewed right here on your computer, and a good brew takes time: about a minute each with a strong graphics chip, five or more without. Each one is poured to your phone the moment it's ready.", 14.sp)
                    Key("Take a seat", enter)
                }
            }
        }
    }
}
