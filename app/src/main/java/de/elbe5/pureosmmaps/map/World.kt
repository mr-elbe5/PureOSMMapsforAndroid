/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.DPoint
import de.elbe5.pureosmmaps.data.DRect
import de.elbe5.pureosmmaps.data.DSize
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sinh
import kotlin.math.tan

/**
 * The Web Mercator world and its coordinate systems.
 *
 * *World coordinates* are the pixels of the whole world at [MAX_ZOOM].
 * *Scaled coordinates* are world coordinates multiplied by a down scale
 * (`2^(zoom - maxZoom)`), the pixels at a zoom level. On Android one map
 * "pixel" is one dp, like a point on iOS.
 */
object World {
    const val MAX_ZOOM = 18
    const val MIN_ZOOM = 4
    const val TILE_EXTENT = 256.0
    val fullExtent = 2.0.pow(MAX_ZOOM) * TILE_EXTENT
    val worldSize = DSize(fullExtent, fullExtent)

    fun projectedLongitude(longitude: Double) = (longitude + 180) / 360.0

    fun projectedLatitude(latitude: Double) =
        (1 - ln(tan(latitude * Math.PI / 180.0) + 1 / cos(latitude * Math.PI / 180.0)) / Math.PI) / 2

    fun worldX(longitude: Double) = round(projectedLongitude(longitude) * fullExtent)
    fun worldY(latitude: Double) = round(projectedLatitude(latitude) * fullExtent)

    fun worldPoint(coordinate: Coordinate) = DPoint(worldX(coordinate.longitude), worldY(coordinate.latitude))

    fun coordinate(worldX: Double, worldY: Double): Coordinate {
        val lon = worldX / fullExtent * 360.0 - 180.0
        val lat = atan(sinh(Math.PI - (worldY / fullExtent) * 2 * Math.PI)) * (180.0 / Math.PI)
        return Coordinate(lat, lon)
    }

    fun coordinate(worldPoint: DPoint) = coordinate(worldPoint.x, worldPoint.y)

    // scaling/zooming

    fun downScaleFromWorld(zoom: Int) = 2.0.pow(zoom - MAX_ZOOM)

    fun zoomLevelAtUpScale(scale: Double): Int {
        if (scale == 0.0) return MAX_ZOOM
        return floor(kotlin.math.log2(scale)).toInt()
    }

    fun zoomLevelAtDownScale(downScale: Double): Int {
        if (downScale == 0.0) return MAX_ZOOM
        return MAX_ZOOM - zoomLevelAtUpScale(1.0 / downScale)
    }

    fun worldRect(scaledRect: DRect, downScale: Double): DRect {
        if (downScale == 0.0) return DRect(0.0, 0.0, 0.0, 0.0)
        return DRect(scaledRect.x / downScale, scaledRect.y / downScale,
            scaledRect.width / downScale, scaledRect.height / downScale)
    }

    /** The coordinate at a scaled point. Points east of the world are wrapped. */
    fun coordinate(scaledPoint: DPoint, downScale: Double): Coordinate {
        if (downScale == 0.0) return Coordinate.ZERO
        var x = scaledPoint.x / downScale
        if (x > worldSize.width) x -= worldSize.width
        return coordinate(x, scaledPoint.y / downScale)
    }

    fun scaledX(longitude: Double, downScale: Double) = round(projectedLongitude(longitude) * fullExtent * downScale)
    fun scaledY(latitude: Double, downScale: Double) = round(projectedLatitude(latitude) * fullExtent * downScale)

    fun scaledPoint(coordinate: Coordinate, downScale: Double) =
        DPoint(scaledX(coordinate.longitude, downScale), scaledY(coordinate.latitude, downScale))

    // zoom related

    fun tileX(longitude: Double, zoom: Int) = floor(projectedLongitude(longitude) * 2.0.pow(zoom)).toInt()
    fun tileY(latitude: Double, zoom: Int) = floor(projectedLatitude(latitude) * 2.0.pow(zoom)).toInt()

    /** The highest zoom at which a world rect fits into a view of the given size. */
    fun getZoomToFit(worldRect: DRect, scaledSize: DSize): Int {
        if (worldRect.height == 0.0) return MAX_ZOOM
        val scaleDiff = min(scaledSize.width / worldRect.width, scaledSize.height / worldRect.height)
        return MAX_ZOOM + min(0, zoomLevelAtUpScale(scaleDiff) + 1)
    }
}

/** A geographic bounding box. */
open class CoordinateRegion(
    val minLatitude: Double = 0.0,
    val maxLatitude: Double = 0.0,
    val minLongitude: Double = 0.0,
    val maxLongitude: Double = 0.0,
) {
    constructor(topLeft: Coordinate, bottomRight: Coordinate) :
            this(bottomRight.latitude, topLeft.latitude, topLeft.longitude, bottomRight.longitude)

    val center get() = Coordinate((minLatitude + maxLatitude) / 2, (minLongitude + maxLongitude) / 2)

    fun toJson() = org.json.JSONObject().apply {
        put("minLatitude", minLatitude)
        put("maxLatitude", maxLatitude)
        put("minLongitude", minLongitude)
        put("maxLongitude", maxLongitude)
    }

    companion object {
        fun fromJson(json: org.json.JSONObject) = CoordinateRegion(
            json.optDouble("minLatitude", 0.0), json.optDouble("maxLatitude", 0.0),
            json.optDouble("minLongitude", 0.0), json.optDouble("maxLongitude", 0.0))
    }
}
