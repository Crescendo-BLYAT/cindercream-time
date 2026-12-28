package com.crescendo.cindertime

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
private fun Press(text: String, onClick: () -> Unit) =
    T(text, 15.sp, weight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A2A33)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp))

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

private fun open(url: String) = Desktop.getDesktop().browse(URI(url))

@Composable
private fun ServerCard() {
    var records by remember { mutableStateOf(Server.records()) }
    var link by remember { mutableStateOf(Server.pairingLink()) }
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { records = Server.records(); link = Server.pairingLink(); kotlinx.coroutines.delay(1000) } }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(18.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        T("Serve your phone", 18.sp, weight = FontWeight.SemiBold)
        val missing = Server.missing
        T(
            missing ?: if (Server.running) "Serving. Each launch composes 12 new records and hands each to your phone as it is finished."
            else "Composes new records on this computer and hands them to a paired phone over your network or Tailscale.",
            14.sp, Text2,
        )
        T("$records records composed here", 14.sp, Text2)
        if (Server.running) T(Server.lastLine, 12.sp, Text2)
        if (missing == null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Server.running) {
                Press(if (showing) "Hide the code" else "Pair a phone") { showing = !showing }
                Press("Stop") { Server.stop() }
            } else Press("Start") { Server.start() }
        }
        val code = link
        if (showing && Server.running && code != null) {
            QrCode(code, Modifier.size(240.dp).align(Alignment.CenterHorizontally))
            T("On your phone open About, press Scan QR code, and point it here.", 14.sp, Text2)
        }
    }
}

@Composable
fun About(back: () -> Unit, onUpdate: () -> Unit) {
    val cards = @Composable {
        UpdateBanner(Version, onUpdate)
        ServerCard()
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(18.dp), Arrangement.spacedBy(8.dp)) {
            T("Free to use", 18.sp, weight = FontWeight.SemiBold)
            T("If it keeps you company late at night, buy me a coffee. Thank you!", 14.sp, Text2)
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
                    Picture("logo.jpg", "Cinder&Cream Time", Modifier.weight(1f, false))
                    T("Lofi caf\u00E9 jazz for late nights", 15.sp, Text2)
                }
                Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 48.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { cards() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                    Picture("logo.jpg", "Cinder&Cream Time", Modifier.padding(top = 36.dp).height(300.dp))
                    T("Lofi caf\u00E9 jazz for late nights", 15.sp, Text2)
                    cards()
                }
            }
        }
        Column(Modifier.padding(16.dp)) { Press("\u2039 Back", back) }
    }
}
