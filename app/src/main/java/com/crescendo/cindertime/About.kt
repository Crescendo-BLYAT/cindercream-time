package com.crescendo.cindertime

import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.window.Dialog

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

private val Blue = Brush.horizontalGradient(listOf(Color(0xFF19CDF5), Color(0xFF2E78FF)))

@Composable
private fun Pill(text: String, fill: Brush, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(52.dp).clip(CircleShape).background(fill).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        T(text, 16.sp, weight = FontWeight.Bold, modifier = Modifier)
    }

@Composable
private fun UnpairBox(close: () -> Unit, unpair: () -> Unit) = Dialog(close) {
    val card = RoundedCornerShape(24.dp)
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(card).background(Color(0xFF1F1F25)).border(1.dp, Color(0xFF34343E), card).padding(20.dp), Arrangement.spacedBy(12.dp)) {
        T("Unpair this computer?", 19.sp, weight = FontWeight.Bold)
        T("New records will stop arriving until you scan its code again. The records you already have stay on your phone.", 14.sp, Sub)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
            Pill("Cancel", SolidColor(Color(0xFF2E2E38)), Modifier.weight(1f), close)
            Pill("Unpair", Blue, Modifier.weight(1f), unpair)
        }
    }
}

/** Which computer the records come from, and how many are kept. */
@Composable
private fun PairedCard(changed: Int, onScanned: (String) -> Unit) {
    val context = LocalContext.current
    var pairing by remember(changed) { mutableStateOf(Link.pairing(context)) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let(onScanned) }
    var kept by remember { mutableStateOf(Library.cached(context)) }
    var leaving by remember { mutableStateOf(false) }
    val card = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(card).background(CardFill).border(1.dp, Edge, card).padding(16.dp), Arrangement.spacedBy(6.dp)) {
        Heading("Records from your computer")
        val idle = Link.brew == Brew.RESTING
        if (pairing != null) Link.online?.let { there ->
            T(
                "\u25CF  " + if (idle) "Your computer is on, but not brewing." else if (there) "Online and brewing" else "Offline", 14.sp,
                if (idle) Color(0xFFFFC766) else if (there) Color(0xFF5FD38D) else Color(0xFFFF7A70), FontWeight.SemiBold,
            )
        }
        if (pairing != null && idle) T("Open Cinder&Cream there, tap the flask, and press Start brewing for new records.", 14.sp, Sub)
        else if (pairing != null) T("Your table's set. Fresh records drift over whenever your computer is nearby. Each one takes a few minutes to brew, so sip slowly.", 14.sp, Sub)
        else BasicText(
            // the flask of the title stands for the button that opens About on the computer
            buildAnnotatedString {
                append("No table booked yet. Open Cinder&Cream Time on your computer, go to ")
                appendInlineContent("flask", "About")
                append(", press Start brewing then Pair phone, and scan the code from here.")
            },
            Modifier.fillMaxWidth(), TextStyle(color = Sub, fontSize = 14.sp, lineHeight = 23.sp),
            inlineContent = mapOf(
                "flask" to InlineTextContent(Placeholder(13.sp, 23.sp, PlaceholderVerticalAlign.Center)) {
                    Image(painterResource(R.drawable.flask), "About", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                },
            ),
        )
        if (pairing == null) T("Fresh records take a little while to brew, so give the first cup a few minutes.", 14.sp, Sub)
        if (kept.isNotEmpty()) T("${kept.size} ${if (kept.size == 1) "record" else "records"} kept, ${kept.sumOf { it.size } / 1_000_000} MB of ${CACHE_LIMIT / 1_000_000} MB", 14.sp, Sub)
        // one button: it pairs, and once paired it unpairs
        Pill(if (pairing == null) "Scan QR code" else "Unpair", Blue, Modifier.fillMaxWidth().padding(top = 6.dp)) {
            if (pairing != null) leaving = true
            else scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setOrientationLocked(false).setPrompt("Point at the code on your computer"))
        }
        if (kept.isNotEmpty()) T("Clear records", 15.sp, weight = FontWeight.SemiBold, modifier = Modifier.clickable(role = Role.Button) {
            Library.trim(context, 0); kept = Library.cached(context)
        }.padding(vertical = 10.dp))
        if (leaving) UnpairBox({ leaving = false }) { Link.unpair(context); pairing = null; leaving = false }
    }
}

private const val PRIVACY = "https://github.com/Crescendo-BLYAT/cindercream-time/blob/main/docs/play/privacy-policy.md"

/** Google Play's version of the support card, laid out as TailPrint Time's: one way to tip, and Reddit beside it. */
@Composable
private fun PlaySupportCard(open: (String) -> Unit) {
    val card = RoundedCornerShape(24.dp)
    val chip = RoundedCornerShape(20.dp)
    val button = Modifier.height(60.dp).clip(chip).background(Color.White).border(1.dp, Color(0xFFD5DBE4), chip)
    Heading("Support the developer")
    Column(Modifier.fillMaxWidth().clip(card).background(CardFill).border(1.dp, Edge, card).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ct_cup), null, Modifier.size(56.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                T("Free to use", 16.sp, weight = FontWeight.SemiBold)
                T("If it keeps you company late at night, buy me a coffee. Tips are 100% voluntary and unlock nothing in the app.", 14.sp, Sub)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f).then(button).clickable(role = Role.Button) { open("https://ko-fi.com/coffeetime_with_crescendo") }.padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ct_cup), null, Modifier.size(34.dp))
                T("Tip the developer", 14.sp, Color(0xFF1A1A20), FontWeight.SemiBold, Modifier)
            }
            Box(Modifier.weight(1f).then(button).clickable(role = Role.Button) { open("https://www.reddit.com/r/CrescendoTime/") }.padding(14.dp), Alignment.Center) {
                Image(painterResource(R.drawable.logo_reddit), "Reddit", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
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
    // the sign melts into the page at its foot, as Attendance Time's does; at its sides too where it does not reach the edges
    val logo = @Composable { sides: Boolean ->
        Image(
            painterResource(R.drawable.logo), "Cinder&Cream Time",
            Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0.70f to Color.Black, 0.775f to Color.Black.copy(alpha = 0.84f), 0.85f to Color.Black.copy(alpha = 0.5f), 0.925f to Color.Black.copy(alpha = 0.16f), 0.995f to Color.Transparent), blendMode = BlendMode.DstIn)
                if (sides) {
                    drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black), blendMode = BlendMode.DstIn)
                }
            },
            contentScale = ContentScale.Crop,
        )
    }
    val cards = @Composable { wide: Boolean ->
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp), Arrangement.spacedBy(12.dp)) {
            if (!wide) Tagline()
            UpdateBanner(version, onUpdate)
            PairedCard(pairings, onScanned)
            if (BuildConfig.PLAY_STORE) PlaySupportCard(open) else {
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
            }
            T("Made by Crescendo_BLYAT \u00B7 v$version", 13.sp, Sub, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center)
            if (BuildConfig.PLAY_STORE) T("Privacy policy", 13.sp, Sub, modifier = Modifier.fillMaxWidth().offset(y = (-6).dp).clickable(role = Role.Button) { open(PRIVACY) }, align = TextAlign.Center)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), Alignment.TopCenter) {
        if (maxWidth > maxHeight) {
            // on its side the sign keeps the left half, and what can be done stands beside it
            Row(Modifier.widthIn(max = 1000.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Column(Modifier.weight(0.45f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f, false)) { logo(true) }
                    Tagline()
                }
                Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 16.dp)) { cards(true) }
            }
        } else {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                logo(false)
                cards(false)
            }
        }
        Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(10.dp).size(48.dp).clip(CircleShape).background(CardFill).clickable(role = Role.Button, onClickLabel = "Back", onClick = back), Alignment.Center) {
            T("\u2039", 30.sp, modifier = Modifier, align = TextAlign.Center)
        }
    }
}
