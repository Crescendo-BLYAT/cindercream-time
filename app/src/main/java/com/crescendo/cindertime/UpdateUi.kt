package com.crescendo.cindertime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The update warning and page, to the shared guide of the "Time" apps, in the About page's dark colours.

private val Fill = Color(0xFF18181D)
private val Line = Color(0xFF292930)
private val Words = Color(0xFFF5F5F8)
private val Faint = Color(0xFFA5A6B3)
private val Pour = Brush.verticalGradient(listOf(Color(0xFFB5651D), Color(0xFF6E3810)))

@Composable
private fun T(text: String, size: TextUnit, color: Color = Words, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier.fillMaxWidth(), align: TextAlign = TextAlign.Start) =
    BasicText(text, modifier, TextStyle(color = color, fontSize = size, lineHeight = size * 1.35f, fontWeight = weight, textAlign = align))

/** A yellow rounded triangle with a brown edge and a near-black exclamation mark. */
@Composable
private fun WarningSign() = Canvas(Modifier.size(44.dp)) {
    val u = size.width / 96f
    val triangle = Path().apply { moveTo(48 * u, 12 * u); lineTo(88 * u, 82 * u); lineTo(8 * u, 82 * u); close() }
    drawPath(triangle, Color(0xFF7A4A00), style = Stroke(14 * u, join = StrokeJoin.Round))
    drawPath(triangle, Color(0xFFFFD21F))
    drawPath(triangle, Color(0xFFFFD21F), style = Stroke(6 * u, join = StrokeJoin.Round))
    drawLine(Color(0xFF1A1206), Offset(48 * u, 38 * u), Offset(48 * u, 58 * u), 9 * u, StrokeCap.Round)
    drawCircle(Color(0xFF1A1206), 5 * u, Offset(48 * u, 71 * u))
}

/** Shown on the About page when a newer release is out; the same pastel red whatever the theme. */
@Composable
fun UpdateBanner(current: String, onGet: () -> Unit) {
    val version = Updates.newest ?: return
    val card = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(card).background(Color(0xFFFFD3D6)).border(2.dp, Color(0xFFF59AA2), card).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WarningSign()
            Column(Modifier.weight(1f)) {
                T("Version $version is out", 17.sp, Color(0xFF4A1015), FontWeight.SemiBold)
                T("You have $current.", 14.sp, Color(0xFF6D262D))
            }
        }
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Color(0xFFB3262F)).clickable(role = Role.Button, onClick = onGet),
            Alignment.Center,
        ) { T("Get the update", 16.sp, Color.White, FontWeight.Bold, Modifier) }
    }
}

/**
 * Every missed version and one button that downloads, filling as it goes, then installs.
 * [releases] is null while GitHub is being asked and empty-handed with [failed].
 */
@Composable
fun UpdatePage(
    current: String, releases: List<Release>?, failed: Boolean, sign: ImageBitmap, caption: String,
    back: () -> Unit, retry: () -> Unit, install: (Release) -> Unit, openPage: () -> Unit, modifier: Modifier = Modifier,
) {
    val top = releases?.firstOrNull()
    val state = Download.state
    val percent = Download.percent
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        BrassBack(onClick = back)
                        BasicText("Update", style = TextStyle(color = Color(0xFFEED59B), fontFamily = yellowtail(), fontSize = 30.sp))
                    }
                    Card {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(sign, "Cinder&Cream Time", Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)))
                            Column {
                                T(top?.let { "Version ${it.version}" } ?: if (failed) "Version unknown" else if (releases == null) "Looking\u2026" else "You're up to date", 18.sp, weight = FontWeight.SemiBold)
                                val weight = top?.takeIf { it.size > 0 }?.let { " \u00B7 ${maxOf(1L, (it.size + 500_000) / 1_000_000)} MB" }.orEmpty()
                                T("You have $current$weight", 14.sp, Faint)
                            }
                        }
                    }
                    if (top != null) T(caption, 13.sp, Faint, align = TextAlign.Center)
                    releases?.forEach { r ->
                        Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            T(r.version, 17.sp, weight = FontWeight.SemiBold, modifier = Modifier)
                            T("New", 12.sp, Color(0xFFFCDFA1), FontWeight.SemiBold, Modifier.clip(CircleShape).background(Color(0xFF3E210B)).padding(horizontal = 9.dp, vertical = 2.dp))
                            T(r.date, 13.sp, Faint, align = TextAlign.End)
                        }
                        Card { T(plain(r.notes), 15.sp) }
                    }
                    Box(Modifier.height(48.dp))
                }
                // what scrolls under the button fades into the page instead of being cut off
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))))
            }
            val label = when {
                failed -> "Try again"
                releases == null -> "Checking\u2026"
                top == null -> null
                top.url == null -> "Open the Releases page"
                state == Download.State.RUNNING -> "Downloading\u2026 $percent%"
                state == Download.State.READY -> "Install"
                else -> "Download"
            }
            val said = when {
                failed -> "Couldn't reach GitHub. Check the internet and try again."
                state == Download.State.FAILED -> "The download didn't finish. Press to try again."
                else -> ""
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                if (said.isNotEmpty()) T(said, 13.sp, Color(0xFFF25C6A), align = TextAlign.Center)
                if (label != null) {
                    val filled = if (state == Download.State.RUNNING) percent / 100f else 1f
                    Box(
                        Modifier.widthIn(max = 684.dp).fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).background(Rim).clickable(enabled = state != Download.State.RUNNING && (releases != null || failed), role = Role.Button) {
                                when {
                                    failed -> retry()
                                    top?.url == null -> openPage()
                                    else -> install(top)
                                }
                            }
                            .padding(2.5.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF180D04))
                            // while it downloads the key fills like a cup
                            .drawBehind { drawRect(if (state == Download.State.RUNNING) Pour else Walnut, size = Size(size.width * filled, size.height)) },
                        Alignment.Center,
                    ) { BasicText(label, style = TextStyle(color = Color(0xFFF6E7C8), fontFamily = yellowtail(), fontSize = 24.sp)) }
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    val card = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().clip(card).background(Fill).border(1.dp, Line, card).padding(16.dp)) { content() }
}

/** The little Markdown release notes use, as plain text: bullets kept, lines wrapped by hand joined. */
fun plain(markdown: String): String {
    val blocks = ArrayList<String>()
    var open = false
    for (raw in markdown.replace("\r", "").lines()) {
        val line = raw.trim()
        when {
            line.isEmpty() -> open = false
            line.startsWith("- ") || line.startsWith("* ") -> { blocks.add("\u2022  " + line.drop(2)); open = true }
            line.startsWith("#") -> { blocks.add(line.trimStart('#', ' ')); open = false }
            open && blocks.isNotEmpty() -> blocks[blocks.lastIndex] = blocks.last() + " " + line
            else -> { blocks.add(line); open = true }
        }
    }
    return blocks.joinToString("\n\n") { it.replace(Regex("""\[([^\]]*)\]\([^)]*\)"""), "$1").replace("**", "").replace("`", "") }
}
