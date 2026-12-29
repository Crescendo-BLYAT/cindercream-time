package com.crescendo.cindertime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.atan2

// The radio in small, drawn into a picture: the home screen widget, and the cover a car shows. The pictures under it are
// cut from the phone's cabinet by tools/radio/pocket.py; the dial is lit as in Deck.kt, but holds still.

/** The widget's picture before it is scaled: layout/widget.xml divides its touch areas by the same numbers. */
const val WIDGET_WIDE = 1080
const val WIDGET_TALL = 1208

private const val COVER = 1038
private const val INK = 0xFF301E0F.toInt()
private const val INK_RED = 0xFF7E2318.toInt()

/** What a likeness shows. */
data class Look(val station: Int, val playing: Boolean, val song: String = "", val sleep: Int = 0)

fun lookNow() = Look(Radio.station, Radio.playing, Radio.record.ifEmpty { if (Radio.playing) Stations[Radio.station].second else "Press play" }, if (Radio.sleepAt == 0L) 0 else Radio.sleepMinutes)

/** The widget, [wide] pixels across. */
fun widgetPicture(context: Context, look: Look, wide: Int): Bitmap = drawn(wide, wide * WIDGET_TALL / WIDGET_WIDE, wide / WIDGET_WIDE.toFloat()) {
    val pen = Pen(context, this)
    pen.put(R.drawable.pocket_widget, 0f, 0f)
    // the picture starts 72 down the cabinet, and the keys have moved up to it
    translate(0f, -72f)
    pen.dial(look)
    pen.letter(look.song, Offset(540f, 965f), 46f, 440f, 0xFF33200E.toInt(), lit = true)
    translate(0f, -550f)
    val p = Plates.Phone
    val names = listOf(if (look.playing) "Pause" else "Play", "Next", if (look.sleep == 0) "Sleep" else "${look.sleep} min")
    val latched = listOf(look.playing, false, look.sleep != 0)
    val down = listOf(R.drawable.p_down_key0, 0, R.drawable.p_down_key2)
    for (i in 0..2) {
        if (latched[i]) pen.patch(down[i], p.keys[i])
        pen.letter(names[i], if (latched[i]) p.keyDown[i] else p.keyUp[i], 46.5f * 1.13f, p.keys[i].width * 0.7f, if (latched[i]) INK_RED else INK)
    }
}

/** The square cover for a car, [side] pixels: the dial on its walnut, tuned to the station. */
fun coverPicture(context: Context, look: Look, side: Int): Bitmap = drawn(side, side, side / COVER.toFloat()) {
    val pen = Pen(context, this)
    pen.put(R.drawable.pocket_cover, 0f, 0f)
    translate(-21f, -72f)
    pen.dial(look)
}

private fun drawn(wide: Int, tall: Int, scale: Float, draw: Canvas.() -> Unit): Bitmap {
    // drawn at twice the size when it is small, so the fine lines on the dial stay smooth
    val twice = scale < 0.5f
    val k = if (twice) 2 else 1
    val big = Bitmap.createBitmap(wide * k, tall * k, Bitmap.Config.ARGB_8888)
    Canvas(big).apply { scale(scale * k, scale * k); draw() }
    return if (twice) Bitmap.createScaledBitmap(big, wide, tall, true) else big
}

private class Pen(private val context: Context, private val canvas: Canvas) {
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    private fun load(id: Int) = BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })

    fun put(id: Int, x: Float, y: Float) = canvas.drawBitmap(load(id), x, y, smooth)

    fun patch(id: Int, box: Rect) = canvas.drawBitmap(load(id), null, RectF(box.left, box.top, box.right, box.bottom), smooth)

    /** A soft light at [at]: colours with their strength at each distance, 0 to 1, out to [reach]; [flat] squeezes it. */
    private fun light(at: Offset, reach: Float, mode: BlendMode, flat: Float, vararg stops: Pair<Float, Int>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.blendMode = mode
        paint.shader = RadialGradient(at.x, at.y, reach, stops.map { it.second }.toIntArray(), stops.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
        canvas.save()
        canvas.scale(1f, flat, at.x, at.y)
        canvas.drawCircle(at.x, at.y, reach, paint)
        canvas.restore()
    }

    private fun ink(rgb: Int, strength: Float) = ((strength * 255).toInt() shl 24) or rgb

    fun dial(look: Look) {
        val p = Plates.Phone
        val wide = p.dial.width
        val tall = p.dial.height
        patch(listOf(R.drawable.p_face0, R.drawable.p_face1, R.drawable.p_face2, R.drawable.p_face3, R.drawable.p_face4)[look.station], p.dial)
        if (look.playing) {
            val burn = 0.95f
            light(p.names[look.station], wide * 0.11f, BlendMode.PLUS, 1f, 0f to ink(0xFF4A1C, 0.16f * burn), 1f to ink(0xFF4A1C, 0f))
            light(p.hub + Offset(0f, tall * 0.04f), wide * 0.3f, BlendMode.PLUS, 1f, 0f to ink(0xFF8418, 0.10f * burn), 1f to ink(0xFF8418, 0f))
            val lamp = p.hub + Offset(0f, tall * 0.215f)
            val across = wide * 0.2f
            light(lamp, across, BlendMode.OVERLAY, 0.66f, 0f to ink(0xFF5A1E, 0.70f * burn), 0.4f to ink(0xFF5A1E, 0.46f * burn), 0.72f to ink(0xFF6420, 0.18f * burn), 1f to ink(0xFF6420, 0f))
            light(lamp, across, BlendMode.SCREEN, 0.66f, 0f to ink(0xFF6252, 0.40f * burn), 1f to ink(0xFF6252, 0f))
            light(lamp, across * 0.55f, BlendMode.SCREEN, 0.66f, 0f to ink(0xFFB45A, 0.22f * burn), 1f to ink(0xFFB45A, 0f))
        } else {
            val w = wide * 590f / 635f
            val h = tall * 403f / 448f
            val c = p.dial.center
            canvas.drawRoundRect(RectF(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2), h * 0.47f, h * 0.47f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink(0, 0.30f) })
        }
        // the needle lies on its picture as it points at the fourth station
        fun bearing(at: Offset) = (atan2(at.y - p.hub.y, at.x - p.hub.x) * 180 / Math.PI).toFloat()
        val needle = load(R.drawable.p_needle)
        for (shadow in listOf(true, false)) {
            val x = if (shadow) 5f else 0f
            val y = if (shadow) 8f else 0f
            val paint = if (!shadow) smooth else Paint(smooth).apply { alpha = 82; colorFilter = PorterDuffColorFilter(0xFF000000.toInt(), PorterDuff.Mode.SRC_IN) }
            canvas.save()
            canvas.rotate(bearing(p.dots[look.station]) - bearing(p.dots[3]), p.hub.x + x, p.hub.y + y)
            canvas.drawBitmap(needle, p.needleAt.x + x, p.needleAt.y + y, paint)
            canvas.restore()
        }
        put(R.drawable.p_hub, p.hubAt.x, p.hubAt.y)
        patch(R.drawable.p_glass, p.dial)
    }

    /** Script lettering, its capitals centred on [at], shrunk if it would pass [most]; [lit] catches light on its lower edge. */
    fun letter(text: String, at: Offset, size: Float, most: Float, color: Int, lit: Boolean = false) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = context.resources.getFont(R.font.yellowtail); textSize = 100f; textAlign = Paint.Align.CENTER }
        val k = minOf(size * 1.02f / 100f, most / paint.measureText(text))
        canvas.save()
        canvas.translate(at.x, at.y)
        canvas.scale(k, k)
        if (lit) canvas.drawText(text, 1f, 41f, paint.apply { this.color = 0xC8FFEEBE.toInt() })
        canvas.drawText(text, 2.2f, 40f, paint.apply { this.color = ink(color and 0xFFFFFF, 0.3f) })
        canvas.drawText(text, 0f, 37f, paint.apply { this.color = color; style = Paint.Style.FILL_AND_STROKE; strokeWidth = 1.7f; strokeJoin = Paint.Join.ROUND })
        canvas.restore()
    }
}
