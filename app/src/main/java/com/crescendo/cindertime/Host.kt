package com.crescendo.cindertime

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

// What the shared screen asks of the machine it runs on. The Windows set has its own of this file.

private val Pictures = mapOf(
    "wood" to R.drawable.wood, "cloth" to R.drawable.cloth, "frame" to R.drawable.frame, "plate" to R.drawable.plate,
    "lever" to R.drawable.lever, "key" to R.drawable.key, "key_down" to R.drawable.key_down,
    "valve_cold" to R.drawable.valve_cold, "valve_hot" to R.drawable.valve_hot, "dialframe" to R.drawable.dialframe,
    "grille" to R.drawable.grille, "card" to R.drawable.card, "sprig" to R.drawable.sprig, "crest" to R.drawable.crest,
    "wings" to R.drawable.wings, "badge" to R.drawable.badge, "inlay" to R.drawable.inlay,
    "corner_tl" to R.drawable.corner_tl, "corner_tr" to R.drawable.corner_tr,
    "corner_bl" to R.drawable.corner_bl, "corner_br" to R.drawable.corner_br,
    "script" to R.drawable.script, "flask" to R.drawable.flask, "time" to R.drawable.time,
)

@Composable
fun loadPicture(name: String): ImageBitmap = ImageBitmap.imageResource(Pictures.getValue(name))

@Composable
fun limelight() = FontFamily(Font(R.font.limelight))

@Composable
fun yellowtail() = FontFamily(Font(R.font.yellowtail))

/** Milliseconds that keep counting while the device sleeps. */
fun now(): Long = SystemClock.elapsedRealtime()

/** The sounds the front of the set makes under the hand, and what else turning the dial stirs. */
class Hands(private val context: Context) {
    fun key() = Engine.key(context)
    fun knob() = Engine.knob(context)
    fun tune() { Engine.tuning(context); refreshWidgets(context) }
}

@Composable
fun rememberHands(): Hands {
    val context = LocalContext.current
    return remember(context) { Hands(context) }
}

/** The knobs and dial, kept in the app's preferences. */
fun Context.radioStore(): Store = object : Store {
    private val p = applicationContext.getSharedPreferences("radio", Context.MODE_PRIVATE)
    override fun get(name: String, otherwise: Float) = (p.all[name] as? Number)?.toFloat() ?: otherwise
    override fun put(values: Map<String, Float>) {
        val edit = p.edit()
        for ((name, value) in values) edit.putFloat(name, value)
        edit.apply()
    }
}
