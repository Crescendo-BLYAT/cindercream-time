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

/** A picture in res/drawable-nodpi by its file name; the plates are too many to list one by one. */
@android.annotation.SuppressLint("DiscouragedApi")
@Composable
fun loadPicture(name: String): ImageBitmap {
    val context = LocalContext.current
    val id = remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
    return ImageBitmap.imageResource(id)
}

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
