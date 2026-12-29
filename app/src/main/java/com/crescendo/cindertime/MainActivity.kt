package com.crescendo.cindertime

import android.Manifest
import android.app.AlertDialog
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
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
    private var updating by mutableStateOf(false)
    private var pairings by mutableStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Link.read(intent.data)?.let { asking = it }
        if (intent.action == SHOW_UPDATE && !BuildConfig.PLAY_STORE) updating = true
    }

    /** A link can come from anywhere, so nothing is paired without a yes. */
    private fun confirm(pairing: Pairing) {
        asking = null
        AlertDialog.Builder(this)
            .setTitle("Pair with this computer?")
            .setMessage("Records will be fetched over Wi-Fi from\n" + pairing.urls.joinToString("\n") + "\nand kept on this phone, up to 2 GB.")
            .setPositiveButton("Pair") { _, _ -> Link.pair(this, pairing); pairings++ }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** While the set is on screen it asks the computer once a minute for what is newly finished. */
    private val poll = object : Runnable {
        override fun run() {
            Link.fetch(this@MainActivity)
            window.decorView.postDelayed(this, 60_000)
        }
    }

    override fun onStart() {
        super.onStart()
        // a tablet stands on its side, with the wide cabinet
        if (resources.configuration.smallestScreenWidthDp >= 600) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        poll.run()
        Link.watch(this)
        thread { lookForUpdate() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // nothing is kept until the overlay has been shown: an update brings its settings along, an uninstall takes them away
        val fresh = getSharedPreferences("radio", MODE_PRIVATE).all.isEmpty()
        Radio.load(radioStore())
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        if (savedInstanceState == null) {
            Link.read(intent?.data)?.let { asking = it }
            if (intent?.action == SHOW_UPDATE && !BuildConfig.PLAY_STORE) updating = true
            // for the one notice a new version gets
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        updating = updating || savedInstanceState?.getBoolean("updating") == true
        UpdateJob.schedule(this)
        setContent {
            asking?.let { LaunchedEffect(it) { confirm(it) } }
            var about by rememberSaveable { mutableStateOf(false) }
            var intro by rememberSaveable { mutableStateOf(fresh) }
            if (updating) {
                BackHandler { updating = false }
                Update { updating = false }
            } else if (about) {
                BackHandler { about = false }
                About({ about = false }, { updating = true }, pairings) { scanned ->
                    val found = Link.read(Uri.parse(scanned))
                    if (found != null) asking = found
                    else Toast.makeText(this, "That is not a Cinder&Cream code", Toast.LENGTH_LONG).show()
                }
            } else {
                Deck(
                    onAbout = { Engine.key(this); about = true },
                    send = { startForegroundService(Intent(this, RadioService::class.java).setAction(it)) },
                    brew = Link.brew,
                )
                if (intro) {
                    // seen once is enough, however the app is left
                    LaunchedEffect(Unit) { Radio.save() }
                    BackHandler { intro = false }
                    Intro(
                        "Welcome in",
                        listOf(
                            "The dial is touchable: drag the needle, or tap a station to tune in.",
                            "The flask is where you pair your computer, which brews new records for you. It lights up when you're connected, and steams while it's brewing.",
                        ),
                        "Pair my computer", "Just listen for now", { intro = false; about = true }, { intro = false },
                    )
                }
            }
        }
    }

    @Composable
    private fun Update(back: () -> Unit) {
        val current = versionName()
        var releases by remember { mutableStateOf<List<Release>?>(null) }
        var failed by remember { mutableStateOf(false) }
        var asked by remember { mutableStateOf(0) }
        LaunchedEffect(asked) {
            failed = false
            withContext(Dispatchers.IO) { runCatching { Updates.missed(current, ::apkName) } }
                .onSuccess { found -> found.firstOrNull()?.let { Download.look(apkFile(it.version), it) }; releases = found }
                .onFailure { failed = true }
        }
        UpdatePage(
            current, releases, failed, loadSign(), "Your records and settings stay as they are.", back,
            retry = { asked++ },
            install = { r ->
                if (Download.state == Download.State.READY) installApk(r.version)
                else Download.start(apkFile(r.version), r) { runOnUiThread { installApk(r.version) } }
            },
            openPage = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updates.PAGE))) },
            modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
        )
    }

    @Composable
    private fun loadSign() = ImageBitmap.imageResource(R.drawable.logo)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("updating", updating)
    }

    override fun onStop() {
        super.onStop()
        window.decorView.removeCallbacks(poll)
        Link.unwatch()
        Radio.save()
        refreshWidgets(this)
    }
}
