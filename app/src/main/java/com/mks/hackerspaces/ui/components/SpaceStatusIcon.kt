package com.mks.hackerspaces.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.map.Plate
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.stateIconUrl
import com.mks.hackerspaces.ui.theme.statusColors
import kotlin.math.min

private const val DARK_PLATE = 0xFF26242E.toInt()

/**
 * The status of a space in a list or a header: its own icon for it if it has one (see
 * [stateIconUrl]) and it is loaded, otherwise the [StatusGlyph]. Both take the same room. The
 * status must be written next to it.
 */
@Composable
fun SpaceStatusIcon(space: Space, size: Dp, modifier: Modifier = Modifier) {
    val state = space.markerState
    val url = stateIconUrl(space)
    val loader = StateIconLoader.get(LocalContext.current)
    val owner = remember { Any() }
    DisposableEffect(loader, url) {
        if (url != null) loader.want(owner, listOf(url))
        onDispose { loader.release(owner) }
    }
    val icon = url?.let { loader[it] }
    if (icon == null) {
        StatusGlyph(state, modifier, size)
        return
    }
    val colors = MaterialTheme.statusColors
    val edge = (if (state == MarkerState.OPEN) colors.open else colors.closed).main.toArgb()
    Canvas(modifier.size(size)) {
        drawIntoCanvas { drawStateIcon(it.nativeCanvas, this.size.minDimension, icon, edge) }
    }
}

/** The icon on a plate, light or dark as it needs, with a thin edge of the status colour. */
private fun drawStateIcon(canvas: Canvas, size: Float, icon: StateIcon, edge: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val stroke = size * 0.06f
    val box = RectF(stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2)
    val corner = size * 0.18f
    paint.color = plateColor(icon.plate)
    canvas.drawRoundRect(box, corner, corner, paint)
    drawFitted(canvas, icon.bitmap, size / 2, size / 2, size * 0.8f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.color = edge
    canvas.drawRoundRect(box, corner, corner, paint)
}

internal fun plateColor(plate: Plate) = if (plate == Plate.DARK) DARK_PLATE else android.graphics.Color.WHITE

/** [bitmap] centred on a point, as big as fits in a square of [side] without distorting it. */
internal fun drawFitted(canvas: Canvas, bitmap: android.graphics.Bitmap, x: Float, y: Float, side: Float, paint: Paint) {
    val scale = min(side / bitmap.width, side / bitmap.height)
    val width = bitmap.width * scale
    val height = bitmap.height * scale
    canvas.drawBitmap(bitmap, null, RectF(x - width / 2, y - height / 2, x + width / 2, y + height / 2), paint)
}
