package com.crescendo.cindertime

import androidx.compose.runtime.getValue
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

fun main() {
    Radio.load(FileStore)
    Runtime.getRuntime().addShutdownHook(Thread { Server.stop() })
    application {
        var about by remember { mutableStateOf(false) }
        Window(
            onCloseRequest = { Radio.save(); Server.stop(); exitApplication() },
            title = "Cinder&Cream Time",
            icon = BitmapPainter(loadPicture("flask")),
            state = rememberWindowState(size = DpSize(1000.dp, 760.dp)),
            onPreviewKeyEvent = {
                if (it.type == KeyEventType.KeyDown && it.key == Key.Spacebar) { send(TOGGLE); true } else false
            },
        ) {
            if (about) About { about = false } else Deck(onAbout = { Engine.key(); about = true }, send = ::send)
        }
    }
}
