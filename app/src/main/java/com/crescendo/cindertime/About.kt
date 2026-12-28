package com.crescendo.cindertime

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.Placeholder
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// This page alone follows the style of Attendance Time: black, soft cards, the logo and the sponsor card.

private val CardFill = Color(0xFF18181D)
private val Edge = Color(0xFF292930)
private val Text1 = Color(0xFFF5F5F8)
private val Sub = Color(0xFFA5A6B3)

@Composable
private fun T(text: String, size: TextUnit, color: Color = Text1, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier.fillMaxWidth(), align: TextAlign = TextAlign.Start) =
    BasicText(text, modifier, TextStyle(color = color, fontSize = size, lineHeight = size * 1.35f, fontWeight = weight, textAlign = align))

@Composable
private fun Tagline() =
    BasicText("Lofi café jazz for late nights", Modifier.fillMaxWidth(), TextStyle(color = Color(0xFFD9B56C), fontFamily = FontFamily(Font(R.font.yellowtail)), fontSize = 22.sp, textAlign = TextAlign.Center))

@Composable
private fun Heading(text: String) =
    BasicText(text, Modifier.fillMaxWidth().semantics { heading() }, TextStyle(color = Color(0xFFF0CF86), fontFamily = FontFamily(Font(R.font.yellowtail)), fontSize = 24.sp))

/** Which computer the records come from, and how many are kept. */
@Composable
private fun PairedCard(changed: Int, onScanned: (String) -> Unit) {
    val context = LocalContext.current
    var pairing by remember(changed) { mutableStateOf(Link.pairing(context)) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let(onScanned) }
    var kept by remember { mutableStateOf(Library.cached(context)) }
    val card = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(card).background(CardFill).border(1.dp, Edge, card).padding(16.dp), Arrangement.spacedBy(6.dp)) {
        Heading("Records from your computer")
        if (pairing != null) T("Your table's set. Fresh records drift over whenever your computer is nearby. Each one takes a few minutes to brew, so sip slowly.", 14.sp, Sub)
        else BasicText(
            // the flask of the title stands for the button that opens About on the computer
            buildAnnotatedString {
                append("No table booked yet. Open Cinder&Cream Time on your computer, go to ")
                appendInlineContent("flask", "About")
                append(", press Start then Pair a phone, and scan the code from here.")
            },
            Modifier.fillMaxWidth(), TextStyle(color = Sub, fontSize = 14.sp, lineHeight = 23.sp),
            inlineContent = mapOf(
                "flask" to InlineTextContent(Placeholder(13.sp, 23.sp, PlaceholderVerticalAlign.Center)) {
                    Image(painterResource(R.drawable.flask), "About", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                },
            ),
        )
        if (pairing == null) T("Fresh records take a little while to brew, so give the first cup a few minutes.", 14.sp, Sub)
        if (kept.isNotEmpty()) T("${kept.size} records kept, ${kept.sumOf { it.size } / 1_000_000} MB of ${CACHE_LIMIT / 1_000_000} MB", 14.sp, Sub)
        Box(
            Modifier.fillMaxWidth().padding(top = 6.dp).height(52.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF19CDF5), Color(0xFF2E78FF))))
                .clickable(role = Role.Button) {
                    scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setOrientationLocked(false).setPrompt("Point at the code on your computer"))
                },
            Alignment.Center,
        ) { T("Scan QR code", 16.sp, weight = FontWeight.Bold, modifier = Modifier) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp)) {
            if (pairing != null) T("Unpair", 15.sp, weight = FontWeight.SemiBold, modifier = Modifier.clickable(role = Role.Button) { Link.unpair(context); pairing = null }.padding(vertical = 10.dp))
            if (kept.isNotEmpty()) T("Clear records", 15.sp, weight = FontWeight.SemiBold, modifier = Modifier.clickable(role = Role.Button) {
                Library.trim(context, 0); kept = Library.cached(context)
            }.padding(vertical = 10.dp))
        }
    }
}

@Composable
fun About(back: () -> Unit, onUpdate: () -> Unit, pairings: Int, onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val open = { url: String ->
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: ActivityNotFoundException) { Toast.makeText(context, "No app here can open $url", Toast.LENGTH_LONG).show() }
    }
    val version = context.versionName()
    val logo = @Composable {
        Image(
            painterResource(R.drawable.logo), "Cinder&Cream Time",
            Modifier.widthIn(max = 380.dp).fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.radialGradient(0.62f to Color.Black, 1f to Color.Transparent, center = center, radius = size.width * 0.68f), blendMode = BlendMode.DstIn)
            },
            contentScale = ContentScale.Fit,
        )
    }
    val cards = @Composable { wide: Boolean ->
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp), Arrangement.spacedBy(12.dp)) {
            if (!wide) Tagline()
            UpdateBanner(version, onUpdate)
            PairedCard(pairings, onScanned)
            val card = RoundedCornerShape(24.dp)
            Column(Modifier.fillMaxWidth().clip(card).background(CardFill).border(1.dp, Edge, card).padding(16.dp), Arrangement.spacedBy(14.dp)) {
                Column {
                    Heading("On the house")
                    T("Free to use. If it keeps you company late at night, buy me a coffee. Thank you!", 14.sp, Sub)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("Ko-fi", R.drawable.logo_kofi, "https://ko-fi.com/coffeetime_with_crescendo"),
                        Triple("PayPal", R.drawable.logo_paypal, "https://paypal.me/CrescendoCoffeeTime"),
                        Triple("Reddit", R.drawable.logo_reddit, "https://www.reddit.com/r/CrescendoTime/"),
                    ).forEach { (name, logo, url) ->
                        val chip = RoundedCornerShape(20.dp)
                        Box(Modifier.weight(1f).height(60.dp).clip(chip).background(Color.White).border(1.dp, Color(0xFFD5DBE4), chip).clickable(role = Role.Button) { open(url) }.padding(14.dp), Alignment.Center) {
                            Image(painterResource(logo), name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
            T("Made by Crescendo_BLYAT \u00B7 v$version", 13.sp, Sub, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), Alignment.TopCenter) {
        if (maxWidth > maxHeight) {
            // on its side the sign keeps the left half, and what can be done stands beside it
            Row(Modifier.widthIn(max = 1000.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Column(Modifier.weight(0.45f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f, false)) { logo() }
                    Tagline()
                }
                Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 16.dp)) { cards(true) }
            }
        } else {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                logo()
                cards(false)
            }
        }
        Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(10.dp).size(48.dp).clip(CircleShape).background(CardFill).clickable(role = Role.Button, onClickLabel = "Back", onClick = back), Alignment.Center) {
            T("\u2039", 30.sp, modifier = Modifier, align = TextAlign.Center)
        }
    }
}
