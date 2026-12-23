package com.mks.hackerspaces.ui

import android.graphics.drawable.Drawable
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.SpaceStatus
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb

@Composable
fun MapScreen(viewModel: SpaceViewModel) {
    val context = LocalContext.current
    val spaces by viewModel.spacesWithLocation.collectAsState()
    val mapFilter by viewModel.mapFilter.collectAsState()
    val sync by viewModel.sync.collectAsState()
    // One drawable per colour shared by every marker: there are a couple hundred of them
    val openMarker = remember(context) { createCustomMarker(context, Color.GREEN) }
    val otherMarker = remember(context) { createCustomMarker(context, Color.GRAY) }

    DisposableEffect(Unit) {
        Configuration.getInstance().load(context, context.getSharedPreferences("osmdroid", 0))
        onDispose { }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                MapView(context).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    controller.setZoom(5.0)
                    controller.setCenter(GeoPoint(50.0, 10.0)) // Default center Europe
                }
            },
            update = { mapView ->
                mapView.overlays.clear()
                
                spaces.forEach { space ->
                    val lat = space.data?.location?.lat
                    val lon = space.data?.location?.lon

                    if (lat != null && lon != null) {
                        val marker = Marker(mapView)
                        marker.position = GeoPoint(lat, lon)
                        marker.title = space.name
                        // Old data doesn't get to claim a space is open
                        val isOpen = space.status == SpaceStatus.OPEN && space.freshness == Freshness.FRESH
                        marker.icon = if (isOpen) openMarker else otherMarker
                        marker.setOnMarkerClickListener { _, _ ->
                            viewModel.selectSpace(space.url)
                            true
                        }
                        mapView.overlays.add(marker)
                    }
                }

                mapView.invalidate()
            }
        )

        // Filter chips
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = mapFilter == MapFilter.MY_SPACES,
                onClick = { viewModel.setMapFilter(MapFilter.MY_SPACES) },
                label = { Text("My Spaces") },
                modifier = Modifier.padding(end = 8.dp)
            )
            FilterChip(
                selected = mapFilter == MapFilter.ALL_SPACES,
                onClick = { viewModel.setMapFilter(MapFilter.ALL_SPACES) },
                label = { Text("All Spaces") }
            )
          }
          SyncBanner(sync)
        }
    }
}

fun createCustomMarker(context: android.content.Context, color: Int): Drawable {
    val radius = 20f
    val bitmap = createBitmap((radius * 2).toInt(), (radius * 2).toInt())
    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
        isAntiAlias = true
        this.color = color
        style = Paint.Style.FILL
    }
    
    // Draw circle
    canvas.drawCircle(radius, radius, radius, paint)
    
    // Draw border
    paint.style = Paint.Style.STROKE
    paint.color = Color.BLACK
    paint.strokeWidth = 2f
    canvas.drawCircle(radius, radius, radius - 1, paint)
    
    return bitmap.toDrawable(context.resources)
}
