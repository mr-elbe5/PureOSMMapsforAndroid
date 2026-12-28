/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.DPoint
import de.elbe5.pureosmmaps.data.DSize
import de.elbe5.pureosmmaps.data.StatusManager
import de.elbe5.pureosmmaps.location.LocationStatus
import org.json.JSONObject
import kotlin.math.floor
import kotlin.math.min

/**
 * The current map viewport (center and zoom), and the logic that decides
 * which tiles are needed.
 *
 * Positions are computed in world coordinates (see [World]); dividing by
 * [downScale] gives scaled coordinates, the dp at the current zoom.
 *
 * When the viewport changes, [updateTiles] does the cheapest of three
 * updates: *offset* (same center tile: only move the tiles), *recycle*
 * (new center tile: build a new tile set, reusing existing tiles), or
 * *complete* (zoom or sources changed: rebuild everything).
 *
 * Only the zoom (as [downScale]) and the center are saved.
 */
object MapStatus {

    private const val STORE_KEY = "mapstatus"

    enum class UpdateType { COMPLETE, RECYCLE, OFFSET }

    /** At this magnification the zoom switches one level up. */
    const val MAX_MAGNIFICATION = 2.0
    /** At this magnification the zoom switches one level down. */
    const val MIN_MAGNIFICATION = 0.5

    var downScale by mutableDoubleStateOf(World.downScaleFromWorld(MapDefaults.startZoom))
        private set
    private val zoom get() = World.zoomLevelAtDownScale(downScale)
    var centerCoordinate by mutableStateOf(MapDefaults.startCoordinate)
        private set
    /** The size of the map view in dp. */
    var viewSize = DSize.ZERO
        private set
    private var centerTile = MapTile.ZERO
    /** The position of the current location relative to the map center, in dp. */
    var currentLocationOffset by mutableStateOf(DSize.ZERO)
        private set

    /**
     * The visual magnification of the map on top of the zoom level, set by
     * pinch gestures and kept after the gesture ends. Not saved.
     */
    var magnification by mutableDoubleStateOf(1.0)
        private set
    private var gestureStartMagnification = 1.0
    private var isMagnifying = false
    /** The view size the current tile grid was built for. */
    private var tileGridSize = DSize.ZERO

    /** The view size in scaled coordinates that must be covered by tiles. */
    private val effectiveViewSize: DSize
        get() {
            val factor = min(magnification, 1.0)
            return DSize(viewSize.width / factor, viewSize.height / factor)
        }

    /** The geographic area currently visible in the map view. */
    val coordinateRegion: CoordinateRegion
        get() {
            val scaledCenter = World.scaledPoint(centerCoordinate, downScale)
            val visibleWidth = viewSize.width / magnification
            val visibleHeight = viewSize.height / magnification
            val topLeft = DPoint(scaledCenter.x - visibleWidth / 2, scaledCenter.y - visibleHeight / 2)
            val bottomRight = DPoint(scaledCenter.x + visibleWidth / 2, scaledCenter.y + visibleHeight / 2)
            return CoordinateRegion(World.coordinate(topLeft, downScale), World.coordinate(bottomRight, downScale))
        }

    fun load() {
        val json = StatusManager.getJson(STORE_KEY) ?: return
        downScale = json.optDouble("downScale", World.downScaleFromWorld(MapDefaults.startZoom))
        if (json.has("latitude") && json.has("longitude")) {
            centerCoordinate = Coordinate(json.getDouble("latitude"), json.getDouble("longitude"))
        }
    }

    fun save() {
        val json = JSONObject()
        json.put("downScale", downScale)
        json.put("latitude", centerCoordinate.latitude)
        json.put("longitude", centerCoordinate.longitude)
        StatusManager.saveJson(STORE_KEY, json)
    }

    /** Updates the tiles for a new view size. Ignored for a zero or unchanged size. */
    fun updateViewSize(size: DSize) {
        if (size.width <= 0 || size.height <= 0 || size == viewSize) return
        viewSize = size
        updateTiles()
        updateCurrentLocationOffset()
    }

    /**
     * Recomputes the center tile and updates the tiles of all layers for the
     * current center, zoom and view size.
     */
    fun updateTiles() {
        if (viewSize == DSize.ZERO) return
        var updateType = UpdateType.COMPLETE
        if (centerTile.tileSource == MapSources.tileSource && centerTile.zoom == zoom) {
            updateType = if (MapViewModel.hasLayersFromSettings()) UpdateType.RECYCLE else UpdateType.COMPLETE
        }
        val scaledCenterPoint = World.scaledPoint(centerCoordinate, downScale)
        val extent = World.TILE_EXTENT
        val centerX = floor((scaledCenterPoint.x - extent / 2) / extent).toInt()
        val centerY = floor((scaledCenterPoint.y - extent / 2) / extent).toInt()
        val tileOffsetX = centerX * extent - scaledCenterPoint.x + extent / 2
        val tileOffsetY = centerY * extent - scaledCenterPoint.y + extent / 2
        var dx = 0.0
        var dy = 0.0
        if (updateType == UpdateType.RECYCLE && centerTile.x == centerX && centerTile.y == centerY) {
            updateType = UpdateType.OFFSET
            dx = tileOffsetX - centerTile.offsetX
            dy = tileOffsetY - centerTile.offsetY
        } else {
            centerTile = MapTile(zoom, centerX, centerY, MapSources.tileSource)
        }
        centerTile.setOffset(tileOffsetX, tileOffsetY)
        if (updateType == UpdateType.OFFSET) {
            for (layer in MapViewModel.layers) {
                for (tile in layer.tiles) tile.changeOffset(dx, dy)
            }
            MapViewModel.tilesMoved()
        } else {
            loadTiles(updateType)
        }
    }

    /** Builds new layers (base map first, then active overlays) and loads their images. */
    private fun loadTiles(updateType: UpdateType) {
        val overlaySources = MapSources.activeOverlaySources
        val recycle = updateType == UpdateType.RECYCLE
        val layers = mutableListOf<Layer>()
        layers.add(Layer(MapSources.tileSource, getTiles(MapSources.tileSource, if (recycle) 0 else -1)))
        overlaySources.forEachIndexed { i, source ->
            layers.add(Layer(source, getTiles(source, if (recycle) i + 1 else -1)))
        }
        MapViewModel.layers = layers
        MapViewModel.loadTileImages()
    }

    /** Rebuilds all layers. */
    fun refresh() {
        loadTiles(UpdateType.COMPLETE)
    }

    /**
     * Returns the tiles for one layer: a grid around the center tile that
     * covers the view plus a margin of two tiles on each side.
     */
    private fun getTiles(tileSource: TileSource, recycleFromLayer: Int): List<MapTile> {
        val list = mutableListOf<MapTile>()
        val gridSize = effectiveViewSize
        tileGridSize = gridSize
        val extent = World.TILE_EXTENT
        val xextra = floor(gridSize.width / extent / 2).toInt() + 2
        val yextra = floor(gridSize.height / extent / 2).toInt() + 2
        val oldLayer = if (recycleFromLayer >= 0) MapViewModel.layers.getOrNull(recycleFromLayer) else null
        for (y in -yextra..yextra) {
            for (x in -xextra..xextra) {
                val tileX = centerTile.x + x
                val tileY = centerTile.y + y
                val tile = oldLayer?.getTile(tileX, tileY) ?: MapTile(zoom, tileX, tileY, tileSource)
                tile.setOffset(centerTile.offsetX + x * extent, centerTile.offsetY + y * extent)
                list.add(tile)
            }
        }
        return list
    }

    fun updateCurrentLocationOffset() {
        val center = World.scaledPoint(centerCoordinate, downScale)
        val location = World.scaledPoint(LocationStatus.coordinate, downScale)
        currentLocationOffset = DSize(location.x - center.x, location.y - center.y)
    }

    private fun setZoom(zoom: Int) {
        downScale = World.downScaleFromWorld(zoom)
        updateTiles()
        updateCurrentLocationOffset()
    }

    fun zoomIn() {
        if (zoom < World.MAX_ZOOM) {
            setZoom(zoom + 1)
            save()
        }
    }

    fun zoomOut() {
        if (zoom > World.MIN_ZOOM) {
            setZoom(zoom - 1)
            save()
        }
    }

    fun moveToCurrentLocation() {
        moveToCoordinate(LocationStatus.coordinate)
    }

    fun moveToCoordinate(coordinate: Coordinate) {
        centerCoordinate = coordinate
        updateTiles()
        updateCurrentLocationOffset()
    }

    fun moveToCoordinateAtZoom(coordinate: Coordinate, zoom: Int) {
        downScale = World.downScaleFromWorld(zoom)
        centerCoordinate = coordinate
        updateTiles()
        updateCurrentLocationOffset()
    }

    /**
     * Updates [magnification] from the value of a pinch gesture, relative to
     * its start. When the magnification reaches [MAX_MAGNIFICATION] (or
     * [MIN_MAGNIFICATION]) the zoom switches one level up (or down) and the
     * magnification is halved (or doubled), so the visible map stays the same.
     */
    fun updateMagnification(gestureMagnification: Double) {
        if (!isMagnifying) {
            isMagnifying = true
            gestureStartMagnification = magnification
        }
        var value = gestureMagnification * gestureStartMagnification
        var zoomChanged = false
        if (value >= MAX_MAGNIFICATION) {
            if (zoom < World.MAX_ZOOM) {
                downScale = World.downScaleFromWorld(zoom + 1)
                gestureStartMagnification /= 2
                value /= 2
                zoomChanged = true
            } else {
                value = MAX_MAGNIFICATION
            }
        } else if (value <= MIN_MAGNIFICATION) {
            if (zoom > World.MIN_ZOOM) {
                downScale = World.downScaleFromWorld(zoom - 1)
                gestureStartMagnification *= 2
                value *= 2
                zoomChanged = true
            } else {
                value = MIN_MAGNIFICATION
            }
        }
        magnification = value
        if (zoomChanged) {
            updateTiles()
            updateCurrentLocationOffset()
        } else {
            extendTileGridIfNeeded()
        }
    }

    /** Ends a pinch gesture. The magnification is kept. */
    fun endMagnification() {
        isMagnifying = false
        save()
    }

    private fun extendTileGridIfNeeded() {
        val needed = effectiveViewSize
        if (needed.width <= tileGridSize.width && needed.height <= tileGridSize.height) return
        loadTiles(if (centerTile.zoom == zoom && MapViewModel.hasLayersFromSettings()) UpdateType.RECYCLE else UpdateType.COMPLETE)
    }

    /** Moves the map by a screen distance in dp, e.g. from a drag gesture. */
    fun moveBy(dx: Double, dy: Double) {
        val center = World.scaledPoint(centerCoordinate, downScale)
        val moved = DPoint(center.x - dx / magnification, center.y - dy / magnification)
        moveToCoordinate(World.coordinate(moved, downScale))
    }
}
