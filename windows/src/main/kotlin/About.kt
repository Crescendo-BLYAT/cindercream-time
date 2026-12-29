package com.crescendo.cindertime

import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Desktop
import java.net.URI

private val Page = Color(0xFF000000)
private val Card = Color(0xFF17171C)
private val Text1 = Color(0xFFF2F2F5)
private val Text2 = Color(0xFFA9A9B2)

@Composable
private fun T(text: String, size: TextUnit, color: Color = Text1, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) =
    BasicText(text, modifier, TextStyle(color = color, fontSize = size, fontWeight = weight))

@Composable
private fun Heading(text: String) = BasicText(text, style = TextStyle(color = Color(0xFFF0CF86), fontFamily = yellowtail(), fontSize = 26.sp))

@Composable
private fun Tagline() = BasicText("Lofi caf\u00E9 jazz for late nights", style = TextStyle(color = Color(0xFFD9B56C), fontFamily = yellowtail(), fontSize = 24.sp))

@Composable
private fun Picture(name: String, description: String, modifier: Modifier) {
    val image = remember(name) { org.jetbrains.skia.Image.makeFromEncoded(packed(name)).toComposeImageBitmap() }
    Image(image, description, modifier)
}

/** A QR code, black on white with its quiet margin. */
@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val cells = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 3)) }
    Canvas(modifier.background(Color.White)) {
        val step = size.width / cells.width
        for (y in 0 until cells.height) for (x in 0 until cells.width) {
            if (cells[x, y]) drawRect(Color.Black, Offset(x * step, y * step), Size(step + 0.5f, step + 0.5f))
        }
    }
}

/** The sign melts into the page at its foot, as Attendance Time's does; [sides] too where it does not reach the edges. */
private fun Modifier.fade(sides: Boolean) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0.70f to Color.Black, 0.775f to Color.Black.copy(alpha = 0.84f), 0.85f to Color.Black.copy(alpha = 0.5f), 0.925f to Color.Black.copy(alpha = 0.16f), 0.995f to Color.Transparent), blendMode = BlendMode.DstIn)
    if (sides) {
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black), blendMode = BlendMode.DstIn)
    }
}

private fun open(url: String) = Desktop.getDesktop().browse(URI(url))

/** What came of the last press of Check update. */
private enum class Asked { NOT, ASKING, NEWEST, FOUND, FAILED }

@Composable
private fun ServerCard() {
    var records by remember { mutableStateOf(Server.records()) }
    var link by remember { mutableStateOf(Server.pairingLink()) }
    var showing by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(Asked.NOT) }
    var letIn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { letIn = withContext(Dispatchers.IO) { phonesLetIn() } }
    LaunchedEffect(Unit) { while (true) { records = Server.records(); link = Server.pairingLink(); delay(1000) } }
    if (asked == Asked.ASKING) LaunchedEffect(Unit) {
        val answered = withContext(Dispatchers.IO) { askForUpdate() }
        asked = if (!answered) Asked.FAILED else if (Updates.newest != null) Asked.FOUND else Asked.NEWEST
    }
    val brewing = Server.brewing
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(18.dp), Arrangement.spacedBy(10.dp)) {
        Heading("Pour one for your phone")
        val missing = Server.missing
        T(
            missing ?: if (brewing) "Brewing and pouring. It brews until there are at least 100 records, then keeps fresh ones coming as your phone plays them."
            else "Your computer is the roaster here. It brews fresh records and pours them to your phone over your own Wi-Fi or Tailscale.",
            14.sp, Text2,
        )
        if (missing == null) {
            T("A good brew takes a few minutes a record, so let it simmer.", 14.sp, Text2)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (brewing) Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFFF9A3C)))
                T(if (brewing) Server.stage.words(records) else "Not brewing, so no new records. Press Start brewing.", 14.sp, if (brewing) Color(0xFFFFC766) else Text2)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            if (brewing) BrassKey("Stop brewing", "stop", Ember, Modifier.weight(1f)) { Server.rest() }
            else BrassKey("Start brewing", "cup", Walnut, Modifier.weight(1f)) { Server.brew() }
            BrassKey(if (showing) "Hide code" else "Pair phone", "phone", Walnut, Modifier.weight(1f)) {
                showing = !showing
                // a phone can be paired without a brew on: the computer only has to answer it
                if (showing && !Server.running) Server.rest()
            }
            BrassKey(if (asked == Asked.ASKING) "Checking\u2026" else "Check update", "again", Walnut, Modifier.weight(1f)) { asked = Asked.ASKING }
        }
        when (asked) {
            Asked.NEWEST -> T("\u2713  You have the newest version (v$Version).", 14.sp, Color(0xFF5FD38D))
            Asked.FOUND -> T("Version ${Updates.newest} is out. Press Get the update above.", 14.sp, Color(0xFFFFC766))
            Asked.FAILED -> T("Couldn't reach GitHub. Check the internet and try again.", 14.sp, Color(0xFFF25C6A))
            else -> {}
        }
        if (showing && missing == null) {
            val code = link
            if (code != null) {
                Box(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(14.dp)).background(Rim).padding(5.dp)) { QrCode(code, Modifier.size(200.dp).clip(RoundedCornerShape(10.dp))) }
                T("On your phone open About, press Pair to PC, and point it here." + if (letIn) "" else " If Windows asks about Python, choose Allow.", 14.sp, Text2)
            } else T("Getting the code ready\u2026", 14.sp, Text2)
        }
    }
}

@Composable
fun About(back: () -> Unit, onUpdate: () -> Unit) {
    val cards = @Composable {
        UpdateBanner(Version, onUpdate)
        ServerCard()
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(18.dp), Arrangement.spacedBy(8.dp)) {
            Heading("On the house")
            T("Free to use. If it keeps you company late at night, buy me a coffee. Thank you!", 14.sp, Text2)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((logo, url) in listOf(
                    "logo_kofi.png" to "https://ko-fi.com/coffeetime_with_crescendo",
                    "logo_paypal.png" to "https://paypal.me/CrescendoCoffeeTime",
                    "logo_reddit.png" to "https://www.reddit.com/r/CrescendoTime/",
                )) Picture(
                    logo, logo.substringAfter('_').substringBefore('.'),
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .clickable(role = Role.Button) { open(url) }.padding(12.dp),
                )
            }
        }
        T("Made by Crescendo_BLYAT \u00B7 v$Version", 13.sp, Text2)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Page)) {
        if (maxWidth > maxHeight) {
            // the sign keeps the left half, and what can be done stands beside it
            Row(Modifier.align(Alignment.TopCenter).widthIn(max = 1100.dp).fillMaxSize().padding(20.dp), Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(0.45f).fillMaxHeight(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Picture("logo.jpg", "Cinder&Cream Time", Modifier.weight(1f, false).aspectRatio(1f).fade(true))
                    Tagline()
                }
                Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 48.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { cards() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                    Picture("logo.jpg", "Cinder&Cream Time", Modifier.fillMaxWidth().aspectRatio(1f).fade(false))
                    Tagline()
                    cards()
                }
            }
        }
        Column(Modifier.padding(16.dp)) { BrassBack(onClick = back) }
    }
}
