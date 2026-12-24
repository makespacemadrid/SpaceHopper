package com.mks.hackerspaces.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.components.drawStatusGlyph
import com.mks.hackerspaces.ui.theme.StatusColors

/** The theme colours the map drawings need, as ARGB ints. */
data class MapPalette(
    val status: StatusColors,
    val surface: Int,
    val onSurface: Int,
    val track: Int,
    val accent: Int,
    val open: Int,
    val unknown: Int,
)

/** Steps of the ring around a cluster, in tenths. */
const val RING_STEPS = 10
const val RING_DIM = "ring-dim"
/** A cluster of places without status only. */
const val RING_LISTED = "ring-listed"
fun ringImage(step: Int) = "ring-$step"

fun markerBitmap(state: MarkerState, palette: MapPalette, density: Float): Bitmap {
    // Those that say nothing are smaller, so that open spaces stand out among them
    val size = ((if (state == MarkerState.NO_STATUS) 25 else 34) * density).toInt()
    val pad = (3 * density).toInt()
    val bitmap = createBitmap(size + 2 * pad, size + 2 * pad)
    val canvas = Canvas(bitmap)
    canvas.translate(pad.toFloat(), pad.toFloat())
    drawStatusGlyph(canvas, size.toFloat(), state, palette.status, halo = palette.surface)
    return bitmap
}

fun listedRingBitmap(palette: MapPalette, density: Float): Bitmap {
    val size = 46 * density
    val bitmap = createBitmap(size.toInt(), size.toInt())
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = palette.surface
    canvas.drawCircle(size / 2, size / 2, size / 2 - density, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2 * density
    paint.color = palette.status.listed.main.toArgb()
    canvas.drawCircle(size / 2, size / 2, size / 2 - 3 * density, paint)
    return bitmap
}

/** A cluster: a disc whose ring shows the share of open spaces. Dimmed: no current data at all. */
fun ringBitmap(step: Int?, palette: MapPalette, density: Float): Bitmap {
    val size = 54 * density
    val bitmap = createBitmap(size.toInt(), size.toInt())
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = palette.surface
    canvas.drawCircle(size / 2, size / 2, size / 2 - density, paint)

    val inset = 4 * density
    val ring = RectF(inset, inset, size - inset, size - inset)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5 * density
    if (step == null) {
        paint.color = palette.unknown
        paint.pathEffect = DashPathEffect(floatArrayOf(6 * density, 5 * density), 0f)
        canvas.drawOval(ring, paint)
        return bitmap
    }
    paint.color = palette.track
    canvas.drawOval(ring, paint)
    paint.color = palette.open
    canvas.drawArc(ring, -90f, 360f * step / RING_STEPS, false, paint)
    return bitmap
}
