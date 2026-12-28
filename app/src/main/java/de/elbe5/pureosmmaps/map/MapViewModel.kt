/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import de.elbe5.pureosmmaps.PureOSMMapsApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A single map tile in the OSM "slippy map" scheme, with its decoded image
 * once loaded and its position as an offset of its center from the view
 * center, in dp.
 */
class MapTile(val zoom: Int, val x: Int, val y: Int, val tileSource: TileSource) {

    companion object {
        val ZERO get() = MapTile(0, 0, 0, MapSources.defaultTileSource)
    }

    var image: ImageBitmap? = null
    var offsetX = 0.0
    var offsetY = 0.0

    /** Unique across sources, e.g. `osm-14-8710-5741`. */
    val id get() = "${tileSource.name}-$zoom-$x-$y"
    val file get() = tileSource.tileFile(zoom, x, y)
    val tileUrl get() = tileSource.tileUrl(zoom, x, y)

    fun setOffset(offsetX: Double, offsetY: Double) {
        this.offsetX = offsetX
        this.offsetY = offsetY
    }

    fun changeOffset(dx: Double, dy: Double) {
        offsetX += dx
        offsetY += dy
    }
}

/** The tiles of one tile source (the base map or an overlay) for the current view. */
class Layer(val tileSource: TileSource, val tiles: List<MapTile>) {
    val id get() = tileSource.name
    fun getTile(x: Int, y: Int) = tiles.firstOrNull { it.x == x && it.y == y }
}

/**
 * Holds the tile layers that the map view displays. [MapStatus] decides
 * which tiles are needed and sets [layers]; this model loads the images.
 * Layer 0 is the base map, the following layers are the active overlays.
 *
 * Tiles are changed in place, so views observe [revision], which is
 * incremented on every change.
 */
object MapViewModel {

    var layers: List<Layer> = emptyList()
        set(value) {
            field = value
            revision++
        }

    var revision by mutableIntStateOf(0)
        private set

    /** IDs of tiles that are currently loading, to avoid duplicate requests. */
    private val loading = mutableSetOf<String>()

    fun tilesMoved() {
        revision++
    }

    /**
     * Loads the images of all tiles that don't have one yet. Because the
     * layers can be rebuilt while a tile loads, the tile is looked up again
     * by ID before the image is stored.
     */
    fun loadTileImages() {
        for (layer in layers) {
            for (tile in layer.tiles) {
                if (tile.image != null || loading.contains(tile.id)) continue
                val layerId = layer.id
                val tileId = tile.id
                val file = tile.file
                val url = tile.tileUrl
                loading.add(tileId)
                PureOSMMapsApp.scope.launch {
                    try {
                        val data = TileProvider.loadData(file, url) ?: return@launch
                        val image = withContext(Dispatchers.Default) {
                            BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap()
                        } ?: return@launch
                        val current = layers.firstOrNull { it.id == layerId }
                            ?.tiles?.firstOrNull { it.id == tileId } ?: return@launch
                        current.image = image
                        revision++
                    } finally {
                        loading.remove(tileId)
                    }
                }
            }
        }
    }

    /** Returns whether the overlay layers match the active overlay sources. */
    fun hasLayersFromSettings(): Boolean {
        val overlaySources = MapSources.activeOverlaySources
        if (layers.size != overlaySources.size + 1) return false
        for (i in overlaySources.indices) {
            if (layers[i + 1].tileSource != overlaySources[i]) return false
        }
        return true
    }
}
