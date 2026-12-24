package com.mks.hackerspaces.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
private const val PLATE_DP = 36f
/** The side of the logo inside its plate. */
const val LOGO_DP = 30f
private const val BADGE_DP = 20f
/** Room for the plate, centred, and the badge sticking out of its corner. */
private const val LOGO_MARKER_DP = 54f
private const val DARK_PLATE = 0xFF26242E.toInt()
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

/**
 * A space with its logo: the logo on a plate, light or dark as it needs, and in the corner the
 * same status glyph as everywhere else. The plate is centred on the place. Null if the logo is
 * blank.
 */
fun logoMarkerBitmap(logo: Bitmap, state: MarkerState, palette: MapPalette, density: Float): Bitmap? {
    val pixels = IntArray(logo.width * logo.height)
    logo.getPixels(pixels, 0, logo.width, 0, 0, logo.width, logo.height)
    val plate = plateFor(pixels) ?: return null

    val size = (LOGO_MARKER_DP * density).toInt()
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val centre = size / 2f
    val half = PLATE_DP / 2 * density
    val box = RectF(centre - half, centre - half, centre + half, centre + half)
    val corner = 8 * density
    // A halo and an edge, so that the plate stands out on light and dark maps
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5 * density
    paint.color = palette.surface
    canvas.drawRoundRect(box, corner, corner, paint)
    paint.style = Paint.Style.FILL
    paint.color = if (plate == Plate.DARK) DARK_PLATE else Color.WHITE
    canvas.drawRoundRect(box, corner, corner, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.5f * density
    paint.color = palette.onSurface
    paint.alpha = 150
    canvas.drawRoundRect(box, corner, corner, paint)
    paint.alpha = 255
    canvas.drawBitmap(logo, centre - logo.width / 2f, centre - logo.height / 2f, paint)

    val badge = BADGE_DP * density
    canvas.translate(centre + half - 0.65f * badge, centre + half - 0.65f * badge)
    drawStatusGlyph(canvas, badge, state, palette.status, halo = palette.surface)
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
