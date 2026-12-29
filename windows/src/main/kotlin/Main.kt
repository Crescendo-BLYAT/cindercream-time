package com.crescendo.cindertime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

private fun send(action: String) {
    when (action) {
        TOGGLE -> if (Radio.playing) Engine.pause() else Engine.play()
        NEXT -> Engine.next()
    }
}

@Composable
private fun Update(back: () -> Unit) {
    var releases by remember { mutableStateOf<List<Release>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(0) }
    LaunchedEffect(asked) {
        failed = false
        withContext(Dispatchers.IO) { runCatching { Updates.missed(Version, ::setupName) } }
            .onSuccess { found -> found.firstOrNull()?.let { Download.look(setupFile(it.version), it) }; releases = found }
            .onFailure { failed = true }
    }
    UpdatePage(
        Version, releases, failed, loadSign(), "Windows closes Cinder&Cream Time while it updates. Your records and settings stay.", back,
        retry = { asked++ },
        install = { r ->
            if (Download.state == Download.State.READY) runSetup(r.version)
            else Download.start(setupFile(r.version), r) { runSetup(r.version) }
        },
        openPage = ::openReleases,
    )
}

@Composable
private fun loadSign() = remember { org.jetbrains.skia.Image.makeFromEncoded(packed("logo.jpg")).toComposeImageBitmap() }

fun main() {
    Radio.load(FileStore)
    Runtime.getRuntime().addShutdownHook(Thread { Setup.stop(); Server.stop() })
    application {
        var about by remember { mutableStateOf(false) }
        var updating by remember { mutableStateOf(false) }
        // once a day, and the answer is remembered in between
        LaunchedEffect(Unit) { while (true) { withContext(Dispatchers.IO) { lookForUpdate() }; delay(60 * 60 * 1000L) } }
        var welcome by remember { mutableStateOf(Setup.needed) }
        LaunchedEffect(Unit) { if (welcome) Setup.start() }
        // a phone paired before finds its computer again as soon as this window opens
        LaunchedEffect(Unit) { if (Server.known) Server.rest() }
        var intro by remember { mutableStateOf(Reminder.due()) }
        val sign = if (Server.brewing) loadPicture("plaque_brewing") to "Brewing" else loadPicture("plaque_idle") to "Not brewing. Tap the flask to start"
        Window(
            onCloseRequest = { Radio.save(); Setup.stop(); Server.stop(); exitApplication() },
            title = "Cinder&Cream Time",
            icon = BitmapPainter(remember { org.jetbrains.skia.Image.makeFromEncoded(packed("icon.png")).toComposeImageBitmap() }),
            // the shape of the radio's own picture, 25 by 18
            state = rememberWindowState(size = DpSize(1125.dp, 850.dp)),
            onPreviewKeyEvent = {
                // nothing behind the welcome can be reached, by keyboard either
                if (welcome || intro && !about && !updating) true else if (it.type == KeyEventType.KeyDown && it.key == Key.Spacebar) { send(TOGGLE); true } else false
            },
        ) {
            if (updating) Update { updating = false } else if (about) About({ about = false }, { updating = true }) else {
                Deck(onAbout = { Engine.key(); about = true }, send = ::send, brew = if (Server.brewing) Brew.BREWING else Brew.AWAY, sign = sign)
                if (intro && !welcome) {
                    LaunchedEffect(Unit) { Reminder.shown() }
                    Intro(
                        "Tune in, then start the brew",
                        listOf(
                            "The dial is touchable: drag the needle, or tap a station to tune in.",
                            "For new music and your phone, tap the flask: press Start brewing, then Pair phone, and scan the code. No brewing, no new records.",
                        ),
                        "Show me", "Not today", { intro = false; about = true }, { intro = false },
                    )
                }
            }
            if (welcome) Welcome { welcome = false }
        }
    }
}
