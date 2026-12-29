package com.crescendo.cindertime

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.TextStyle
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
        "checkpoints/acestep-v15-sft/model.safetensors", "checkpoints/acestep-5Hz-lm-1.7B/model.safetensors",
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
private fun Words(text: String, size: TextUnit, family: FontFamily = FontFamily.Serif, color: Color = Milk, modifier: Modifier = Modifier.fillMaxWidth()) =
    BasicText(text, modifier, TextStyle(color = color, fontFamily = family, fontSize = size, lineHeight = size * 1.4f, textAlign = TextAlign.Center))

/** A sentence with the flask of the title standing for the button that opens About Me. */
@Composable
private fun Title(text: String, size: TextUnit) =
    BasicText(text, style = TextStyle(color = Color(0xFFFFDC8C), fontFamily = yellowtail(), fontSize = size, shadow = Shadow(Color(0x99FF8C1E), Offset(0f, 2f), 18f)))

@Composable
private fun Key(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(Brush.verticalGradient(Gilt)).clickable(role = Role.Button, onClick = onClick).padding(3.dp)
            .clip(CircleShape).background(Color(0xFF4A2A10)).padding(horizontal = 30.dp, vertical = 8.dp),
    ) { Words(text, 24.sp, yellowtail(), Milk, Modifier) }
}

/** The needle hangs on a damped spring: it sways a little to either side of the true figure as the download moves it. */
@Composable
private fun Gauge(part: Float) {
    val goal by rememberUpdatedState(part.coerceIn(0f, 1f) * 100f)
    var needle by remember { mutableStateOf(part.coerceIn(0f, 1f) * 100f) }
    var seconds by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        var speed = 0f
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else minOf(0.033f, (now - last) / 1e9f)
            last = now
            seconds = (now / 1e9 % 1000.0).toFloat()
            val sway = if (goal >= 100f) 0f else 1.5f * sin(seconds * 2.4f) + 0.7f * sin(seconds * 5.7f)
            speed += (38f * (goal + sway - needle) - 5.2f * speed) * dt
            needle += speed * dt
        }
    }
    BrassGauge(needle, seconds, goal / 100f, Modifier.size(350.dp))
}

private val Moods = listOf("Grinding the beans", "Warming the valves", "Tuning up the upright bass", "Brushing the snare", "Polishing the saxophone", "Setting out the cups")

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
        val card = RoundedCornerShape(30.dp)
        val wood = loadPicture("wood")
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth()
                .shadow(34.dp, card, ambientColor = Color(0xFFFF8014), spotColor = Color(0xFFFF8014))
                .clip(card).background(Brush.linearGradient(listOf(Color(0xFFFFEDB4), Color(0xFFC9932F), Color(0xFF7A5016), Color(0xFFE2B35A), Color(0xFF6B4410))))
                .padding(7.dp).clip(RoundedCornerShape(23.dp))
                .drawBehind {
                    val over = maxOf(size.width / wood.width, size.height / wood.height)
                    drawImage(wood, dstSize = IntSize((wood.width * over).toInt(), (wood.height * over).toInt()))
                    drawRect(Brush.verticalGradient(listOf(Color(0x731E0C02), Color(0xC7140801))))
                }
                .verticalScroll(rememberScrollState()).padding(horizontal = 30.dp, vertical = 16.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            when (state) {
                Setup.State.BREWING -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(loadPicture("flask"), null, Modifier.height(52.dp))
                        Title("Brewing your first pot", 42.sp)
                    }
                    Words("Pull up a chair, friend. The valves are warming.", 15.sp, color = Color(0xFFE8D2A4))
                    Gauge(if (total > 0) done.toFloat() / total else 0f)
                    val part = if (total > 0) done.toFloat() / total else 0f
                    Words(Moods[(part * 6).toInt().coerceIn(0, 5)] + "\u2026", 25.sp, yellowtail(), Color(0xFFFFC766))
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFFEDB4), Color(0xFFC9932F))))
                            .border(2.dp, Color(0xFF6B4410), RoundedCornerShape(8.dp)).padding(horizontal = 24.dp, vertical = 4.dp),
                    ) { Words(if (total > 0) "${gigabytes(done)} of ${gigabytes(total)} GB  \u00B7  ${done * 100 / total}% poured" else "Measuring the pot", 17.sp, limelight(), Roast, Modifier) }
                    Words("The house band only moves in once. Stay online with this window open; if you slip away, we'll carry on where we left off.", 13.sp, color = Color(0xFFCBB08A))
                }
                Setup.State.COLD -> {
                    Image(loadPicture("flask"), null, Modifier.height(66.dp))
                    Title("Oh, the pot went cold", 40.sp)
                    Words("We couldn't finish fetching the music. Check that you're online and have about 13 GB to spare, and we'll carry on right where we stopped.", 15.sp)
                    Key("Warm it up again", retry)
                }
                Setup.State.READY -> {
                    Image(loadPicture("flask"), null, Modifier.height(66.dp))
                    Title("Ready to listen", 44.sp)
                    Words("Your table is set. The very first record may take several minutes to brew, depending on your computer. After that, fresh ones keep arriving.", 15.sp)
                    Words("To bring the music to your phone, tap the flask at the top of the radio, press Start brewing, then Pair phone, and scan the code from your phone.", 15.sp)
                    Key("Take a seat", enter)
                }
            }
        }
    }
}
