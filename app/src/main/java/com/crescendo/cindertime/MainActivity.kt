package com.crescendo.cindertime

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Radio.load(this)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            var about by rememberSaveable { mutableStateOf(false) }
            if (about) {
                BackHandler { about = false }
                About { about = false }
            } else {
                Deck(
                    onAbout = { Engine.key(assets); about = true },
                    send = { startForegroundService(Intent(this, RadioService::class.java).setAction(it)) },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        Radio.save()
        refreshWidgets(this)
    }
}
