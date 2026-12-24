package com.mks.hackerspaces.ui.components

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.theme.StatusColors
import com.mks.hackerspaces.ui.theme.statusColors

/*
 * The signature of the app: every status has its own shape, symbol and colour, so it never
 * depends on colour alone. Circle and tick: open. Square and cross: closed. Diamond and "?":
 * unknown. Old data: the same shape, hollow and dashed, with a clock. Hexagon and hammer, in the
 * app's indigo: a fablab, which publishes no status. Drawn on a plain Canvas so
 * that lists and map markers are exactly the same picture.
 */
fun drawStatusGlyph(canvas: Canvas, size: Float, state: MarkerState, colors: StatusColors, halo: Int? = null) {
    val tone = when (state) {
        MarkerState.OPEN, MarkerState.STALE_OPEN -> colors.open
        MarkerState.CLOSED, MarkerState.STALE_CLOSED -> colors.closed
        MarkerState.UNKNOWN -> colors.unknown
        MarkerState.NO_STATUS -> colors.listed
    }
    val inset = size * 0.08f
    val box = RectF(inset, inset, size - inset, size - inset)
    val c = size / 2
    val shape = Path().apply {
        when (state) {
            MarkerState.OPEN, MarkerState.STALE_OPEN -> addOval(box, Path.Direction.CW)
            MarkerState.CLOSED, MarkerState.STALE_CLOSED -> addRoundRect(box, size * 0.14f, size * 0.14f, Path.Direction.CW)
            MarkerState.UNKNOWN -> {
                moveTo(c, size * 0.02f); lineTo(size * 0.98f, c); lineTo(c, size * 0.98f); lineTo(size * 0.02f, c); close()
            }
            MarkerState.NO_STATUS -> {
                moveTo(c, size * 0.03f); lineTo(size * 0.91f, size * 0.27f); lineTo(size * 0.91f, size * 0.73f)
                lineTo(c, size * 0.97f); lineTo(size * 0.09f, size * 0.73f); lineTo(size * 0.09f, size * 0.27f); close()
            }
        }
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (halo != null) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.16f
        paint.color = halo
        canvas.drawPath(shape, paint)
    }
    paint.style = Paint.Style.FILL
    paint.color = if (state.isStale) tone.container.toArgb() else tone.main.toArgb()
    canvas.drawPath(shape, paint)

    paint.style = Paint.Style.STROKE
    paint.color = if (state.isStale) tone.main.toArgb() else tone.onMain.toArgb()
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    if (state.isStale) {
        paint.strokeWidth = size * 0.08f
        paint.pathEffect = DashPathEffect(floatArrayOf(size * 0.14f, size * 0.12f), 0f)
        canvas.drawPath(shape, paint)
        paint.pathEffect = null
        // A clock
        paint.strokeWidth = size * 0.08f
        canvas.drawCircle(c, c, size * 0.2f, paint)
        canvas.drawLine(c, c, c, c - size * 0.12f, paint)
        canvas.drawLine(c, c, c + size * 0.09f, c, paint)
        return
    }
    paint.strokeWidth = size * 0.11f
    when (state) {
        MarkerState.NO_STATUS -> {
            // A hammer: handle and head
            canvas.drawLine(size * 0.34f, size * 0.68f, size * 0.56f, size * 0.46f, paint)
            paint.strokeWidth = size * 0.17f
            canvas.drawLine(size * 0.49f, size * 0.31f, size * 0.69f, size * 0.51f, paint)
        }
        MarkerState.OPEN -> canvas.drawPath(
            Path().apply { moveTo(size * 0.3f, size * 0.52f); lineTo(size * 0.44f, size * 0.66f); lineTo(size * 0.71f, size * 0.37f) },
            paint,
        )
        MarkerState.CLOSED -> {
            canvas.drawLine(size * 0.35f, size * 0.35f, size * 0.65f, size * 0.65f, paint)
            canvas.drawLine(size * 0.65f, size * 0.35f, size * 0.35f, size * 0.65f, paint)
        }
        else -> {
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = size * 0.54f
            paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText("?", c, c - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }
}

/** [description] is null when the status is also written next to the glyph. */
@Composable
fun StatusGlyph(state: MarkerState, modifier: Modifier = Modifier, size: Dp = 24.dp, description: String? = null) {
    val colors = MaterialTheme.statusColors
    val semantics = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(modifier.size(size).then(semantics)) {
        drawIntoCanvas { drawStatusGlyph(it.nativeCanvas, this.size.minDimension, state, colors) }
    }
}
