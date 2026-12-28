/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Log
import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.DPoint
import de.elbe5.pureosmmaps.data.DRect
import de.elbe5.pureosmmaps.data.DSize
import de.elbe5.pureosmmaps.map.MapSources
import de.elbe5.pureosmmaps.map.TileProvider
import de.elbe5.pureosmmaps.map.World
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The geometry of a track preview: a square of [PREVIEW_SIZE] units at the
 * highest zoom at which the track fits, centered on the track. Used to
 * create the image and to map taps on it to trackpoints.
 */
class PreviewGeometry private constructor(
    val size: DSize,
    val zoom: Int,
    val downScale: Double,
    val scaledWorldViewRect: DRect,
    private val worldViewRect: DRect,
) {
    companion object {
        const val PREVIEW_SIZE = 512.0
        private const val USABLE_SHARE = 0.9

        fun create(trackpoints: List<Trackpoint>): PreviewGeometry? {
            val trackRect = trackpoints.boundingMapRect ?: return null
            val size = DSize(PREVIEW_SIZE, PREVIEW_SIZE)
            val zoom = zoomToFit(trackRect, size)
            val downScale = World.downScaleFromWorld(zoom)
            val center = World.scaledPoint(World.coordinate(trackRect.center), downScale)
            val scaledRect = DRect(center.x - size.width / 2, center.y - size.height / 2, size.width, size.height)
            val worldRect = World.worldRect(scaledRect, downScale)
            if (worldRect.isEmpty) return null
            return PreviewGeometry(size, zoom, downScale, scaledRect, worldRect)
        }

        private fun zoomToFit(worldRect: DRect, size: DSize): Int {
            val extent = max(worldRect.width, worldRect.height)
            if (extent <= 0) return World.MAX_ZOOM
            val usable = min(size.width, size.height) * USABLE_SHARE
            return World.MAX_ZOOM + min(0, World.zoomLevelAtUpScale(usable / extent))
        }
    }

    /** The position of a coordinate in the image, in preview units. */
    fun imagePoint(coordinate: Coordinate): DPoint {
        val p = World.worldPoint(coordinate)
        return DPoint((p.x - worldViewRect.minX) * downScale, (p.y - worldViewRect.minY) * downScale)
    }

    fun nearestTrackpointIndex(imagePoint: DPoint, trackpoints: List<Trackpoint>): Int? {
        var nearest: Int? = null
        var minDistance = Double.MAX_VALUE
        trackpoints.forEachIndexed { idx, tp ->
            val p = imagePoint(tp.coordinate)
            val dx = p.x - imagePoint.x
            val dy = p.y - imagePoint.y
            val d = dx * dx + dy * dy
            if (d < minDistance) {
                minDistance = d
                nearest = idx
            }
        }
        return nearest
    }
}

/** Creates track preview images: the base map tiles with the track in orange. */
object TrackImageCreator {

    /** Pixels per preview unit, for a sharp image on high density screens. */
    private const val RENDER_SCALE = 2f

    suspend fun createImage(track: Track): Boolean {
        val points = track.trackpoints.toList()
        val geometry = PreviewGeometry.create(points) ?: return false
        val source = MapSources.tileSource
        val extent = World.TILE_EXTENT
        val rect = geometry.scaledWorldViewRect
        val minTileX = floor(rect.minX / extent).toInt()
        val minTileY = floor(rect.minY / extent).toInt()
        val maxTileX = minTileX + (geometry.size.width / extent).toInt() + 1
        val maxTileY = minTileY + (geometry.size.height / extent).toInt() + 1
        val bitmap = Bitmap.createBitmap(
            (geometry.size.width * RENDER_SCALE).toInt(),
            (geometry.size.height * RENDER_SCALE).toInt(),
            Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(242, 242, 247))
        canvas.scale(RENDER_SCALE, RENDER_SCALE)
        val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)
        for (x in minTileX..maxTileX) {
            for (y in minTileY..maxTileY) {
                val data = TileProvider.loadData(source.tileFile(geometry.zoom, x, y),
                    source.tileUrl(geometry.zoom, x, y)) ?: continue
                val tile = withContext(Dispatchers.Default) {
                    BitmapFactory.decodeByteArray(data, 0, data.size)
                } ?: continue
                val left = (x * extent - rect.minX).toFloat()
                val top = (y * extent - rect.minY).toFloat()
                canvas.drawBitmap(tile, null, RectF(left, top, left + extent.toFloat(), top + extent.toFloat()), tilePaint)
            }
        }
        if (points.isNotEmpty()) {
            val path = Path()
            points.forEachIndexed { i, tp ->
                val p = geometry.imagePoint(tp.coordinate)
                if (i == 0) path.moveTo(p.x.toFloat(), p.y.toFloat()) else path.lineTo(p.x.toFloat(), p.y.toFloat())
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = Color.rgb(255, 149, 0)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(path, paint)
        }
        return withContext(Dispatchers.IO) {
            try {
                track.previewFile.parentFile?.mkdirs()
                FileOutputStream(track.previewFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                true
            } catch (e: Exception) {
                Log.w("TrackImageCreator", "preview could not be saved: ${e.message}")
                false
            }
        }
    }
}
