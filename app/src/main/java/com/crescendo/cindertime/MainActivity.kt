package com.crescendo.cindertime

import android.app.AlertDialog
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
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
    private var asking by mutableStateOf<Pairing?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Link.read(intent.data)?.let { asking = it }
    }

    /** A link can come from anywhere, so nothing is paired without a yes. */
    private fun confirm(pairing: Pairing) {
        asking = null
        AlertDialog.Builder(this)
            .setTitle("Pair with this computer?")
            .setMessage("Records will be fetched over Wi-Fi from\n" + pairing.urls.joinToString("\n") + "\nand kept on this phone, up to 2 GB.")
            .setPositiveButton("Pair") { _, _ -> Link.pair(this, pairing) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onStart() {
        super.onStart()
        Link.fetch(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Radio.load(this)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        if (savedInstanceState == null) Link.read(intent?.data)?.let { asking = it }
        setContent {
            asking?.let { LaunchedEffect(it) { confirm(it) } }
            var about by rememberSaveable { mutableStateOf(false) }
            if (about) {
                BackHandler { about = false }
                About { about = false }
            } else {
                Deck(
                    onAbout = { Engine.key(this); about = true },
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
