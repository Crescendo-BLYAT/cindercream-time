package com.crescendo.cindertime

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// The radio's materials. The pictures are rendered in 3D by tools/render_radio.py.

val Brass = Color(0xFFD3A55C)
val BrassLight = Color(0xFFF6DCA0)
val Cream = Color(0xFFF3E6C8)
val Ink = Color(0xFF2A170B)
val Amber = Color(0xFFFF9E3D)
val Needle = Color(0xFFB8200F)

class Art(
    val wood: ImageBitmap, val cloth: ImageBitmap, val frame: ImageBitmap, val plate: ImageBitmap,
    val lever: ImageBitmap, val key: ImageBitmap, val keyDown: ImageBitmap,
    val cold: ImageBitmap, val hot: ImageBitmap,
    val dial: ImageBitmap, val sprig: ImageBitmap, val crest: ImageBitmap, val wings: ImageBitmap, val badge: ImageBitmap, val grille: ImageBitmap, val card: ImageBitmap, val inlay: ImageBitmap,
    /** Top left, top right, bottom left, bottom right. */
    val corners: List<ImageBitmap>,
)

@Composable
fun rememberArt(): Art {
    val wood = ImageBitmap.imageResource(R.drawable.wood)
    val cloth = ImageBitmap.imageResource(R.drawable.cloth)
    val frame = ImageBitmap.imageResource(R.drawable.frame)
    val plate = ImageBitmap.imageResource(R.drawable.plate)
    val lever = ImageBitmap.imageResource(R.drawable.lever)
    val key = ImageBitmap.imageResource(R.drawable.key)
    val keyDown = ImageBitmap.imageResource(R.drawable.key_down)
    val cold = ImageBitmap.imageResource(R.drawable.valve_cold)
    val hot = ImageBitmap.imageResource(R.drawable.valve_hot)
    val dial = ImageBitmap.imageResource(R.drawable.dialframe)
    val grille = ImageBitmap.imageResource(R.drawable.grille)
    val card = ImageBitmap.imageResource(R.drawable.card)
    val sprig = ImageBitmap.imageResource(R.drawable.sprig)
    val crest = ImageBitmap.imageResource(R.drawable.crest)
    val wings = ImageBitmap.imageResource(R.drawable.wings)
    val badge = ImageBitmap.imageResource(R.drawable.badge)
    val inlay = ImageBitmap.imageResource(R.drawable.inlay)
    val corners = listOf(R.drawable.corner_tl, R.drawable.corner_tr, R.drawable.corner_bl, R.drawable.corner_br).map { ImageBitmap.imageResource(it) }
    return remember { Art(wood, cloth, frame, plate, lever, key, keyDown, cold, hot, dial, sprig, crest, wings, badge, grille, card, inlay, corners) }
}

/** Draws [image] into the given box. */
fun DrawScope.picture(image: ImageBitmap, at: Offset, box: Size, alpha: Float = 1f) =
    drawImage(image, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()), dstSize = IntSize(box.width.roundToInt(), box.height.roundToInt()), alpha = alpha)

/** Fills the box with the middle of [image], keeping its shape. */
fun DrawScope.cover(image: ImageBitmap, at: Offset = Offset.Zero, box: Size = size, alpha: Float = 1f) {
    val k = maxOf(box.width / image.width, box.height / image.height)
    val w = (box.width / k).roundToInt().coerceIn(1, image.width)
    val h = (box.height / k).roundToInt().coerceIn(1, image.height)
    drawImage(
        image, IntOffset((image.width - w) / 2, (image.height - h) / 2), IntSize(w, h),
        IntOffset(at.x.roundToInt(), at.y.roundToInt()), IntSize(box.width.roundToInt(), box.height.roundToInt()), alpha = alpha,
    )
}

/** Stretches only the straight runs of [image], so its corners keep their shape at any size. [corner] is their size on screen. */
fun DrawScope.nine(image: ImageBitmap, slice: Int, corner: Float, at: Offset = Offset.Zero, box: Size = size) {
    val c = minOf(corner, box.width / 2, box.height / 2).roundToInt()
    val sx = intArrayOf(0, slice, image.width - slice, image.width)
    val sy = intArrayOf(0, slice, image.height - slice, image.height)
    val x0 = at.x.roundToInt()
    val y0 = at.y.roundToInt()
    val dx = intArrayOf(x0, x0 + c, x0 + box.width.roundToInt() - c, x0 + box.width.roundToInt())
    val dy = intArrayOf(y0, y0 + c, y0 + box.height.roundToInt() - c, y0 + box.height.roundToInt())
    for (i in 0..2) for (j in 0..2) {
        val w = dx[i + 1] - dx[i]
        val h = dy[j + 1] - dy[j]
        if (w > 0 && h > 0) drawImage(image, IntOffset(sx[i], sy[j]), IntSize(sx[i + 1] - sx[i], sy[j + 1] - sy[j]), IntOffset(dx[i], dy[j]), IntSize(w, h))
    }
}

/** The brass bezel round the edge of a window. */
fun DrawScope.bezel(art: Art, corner: Float, at: Offset = Offset.Zero, box: Size = size) = nine(art.frame, 130, corner, at, box)

fun clothBrush(art: Art) = ShaderBrush(ImageShader(art.cloth, TileMode.Mirror, TileMode.Mirror))

/** A sunken opening in the cabinet: the wood falls away into shadow round it. */
fun DrawScope.recess(corner: Float, spread: Float) {
    for (i in 4 downTo 1) {
        val g = spread * i / 4
        drawRoundRect(Color.Black.copy(alpha = 0.13f), Offset(-g, -g * 0.6f), Size(size.width + 2 * g, size.height + 1.8f * g), CornerRadius(corner + g))
    }
}

/** A sheen lying across glass. */
val Glass = Brush.linearGradient(0f to Color.White.copy(alpha = 0.20f), 0.28f to Color.White.copy(alpha = 0.04f), 0.5f to Color.Transparent, 1f to Color.White.copy(alpha = 0.07f))

/** The soft shadow a part standing proud of the cabinet throws, lamp above and a little to the left. */
fun DrawScope.cast(image: ImageBitmap, at: Offset, size: Size, depth: Float) {
    val dark = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = 0.13f))
    for (i in 1..5) {
        val d = depth * i / 5
        drawImage(
            image, dstOffset = androidx.compose.ui.unit.IntOffset((at.x + d * 0.5f).toInt(), (at.y + d).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), colorFilter = dark,
        )
    }
}

@Composable
fun limelight() = FontFamily(Font(R.font.limelight))

@Composable
fun yellowtail() = FontFamily(Font(R.font.yellowtail))

/** One line that shrinks to fit. */
@Composable
fun Label(
    text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, family: FontFamily = FontFamily.Serif,
    bold: Boolean = true, spacing: TextUnit = 0.sp, shadow: Shadow? = null,
) = BasicText(
    text, modifier, maxLines = 1, softWrap = false,
    style = TextStyle(color = color, fontFamily = family, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, letterSpacing = spacing, shadow = shadow),
    autoSize = TextAutoSize.StepBased(5.sp, size, 0.5.sp),
)
