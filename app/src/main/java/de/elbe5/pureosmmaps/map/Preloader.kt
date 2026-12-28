/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.PureOSMMapsApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext

/** The tile coordinates of one zoom level of a [TileRegion]. */
class TileGrid(val zoom: Int, val minX: Int, val maxX: Int, val minY: Int, val maxY: Int) {
    val size get() = (maxX - minX + 1) * (maxY - minY + 1)

    inline fun forEach(action: (zoom: Int, x: Int, y: Int) -> Unit) {
        for (y in minY..maxY) for (x in minX..maxX) action(zoom, x, y)
    }
}

/** A geographic region with a zoom range and all the tiles that cover it. */
class TileRegion(region: CoordinateRegion, val minZoom: Int, val maxZoom: Int) {

    val grids: List<TileGrid> = (minZoom..maxZoom).map { z ->
        TileGrid(z,
            World.tileX(region.minLongitude, z), World.tileX(region.maxLongitude, z),
            World.tileY(region.maxLatitude, z), World.tileY(region.minLatitude, z))
    }

    /** The total number of tiles over all zoom levels. */
    val size get() = grids.sumOf { it.size }

    /** Counts the tiles that are in the cache of a source. Reads the file system once per tile. */
    fun countExistingTiles(source: TileSource): Int {
        var count = 0
        grids.forEach { grid -> grid.forEach { z, x, y -> if (source.tileFile(z, x, y).exists()) count++ } }
        return count
    }
}

/**
 * Downloads all tiles of a region and zoom range in advance for offline use,
 * at most two at the same time. Tiles are loaded for the current base map;
 * overlays are not preloaded. Sources whose servers forbid bulk downloading
 * can't be preloaded (see [TileSource.allowsPreload]).
 */
class MapPreloader {

    var downloading by mutableStateOf(false)
        private set
    var allPreloadTiles by mutableIntStateOf(0)
        private set
    var existingTiles by mutableIntStateOf(0)
        private set
    var preloadErrors by mutableIntStateOf(0)
        private set

    private var tileRegion: TileRegion? = null
    private var countJob: Job? = null
    private var downloadJob: Job? = null

    /** Sets the region to preload and counts the cached tiles. A running download is cancelled. */
    fun setTileRegion(region: TileRegion) {
        cancelDownload()
        tileRegion = region
        allPreloadTiles = region.size
        countExisting()
    }

    private fun countExisting() {
        val region = tileRegion ?: return
        val source = MapSources.tileSource
        countJob?.cancel()
        countJob = PureOSMMapsApp.scope.launch {
            existingTiles = withContext(Dispatchers.IO) { region.countExistingTiles(source) }
        }
    }

    /**
     * Starts downloading all tiles of the region that are not cached.
     *
     * @return `false` if a download is already running or preloading is not allowed.
     */
    fun startDownload(): Boolean {
        val region = tileRegion ?: return false
        val source = MapSources.tileSource
        if (downloading || !source.allowsPreload) return false
        preloadErrors = 0
        downloading = true
        downloadJob = PureOSMMapsApp.scope.launch {
            val semaphore = Semaphore(2)
            try {
                coroutineScope {
                    for (grid in region.grids) {
                        for (y in grid.minY..grid.maxY) for (x in grid.minX..grid.maxX) {
                            ensureActive()
                            val file = source.tileFile(grid.zoom, x, y)
                            if (withContext(Dispatchers.IO) { file.exists() }) continue
                            semaphore.acquire()
                            launch {
                                try {
                                    val data = TileProvider.fetch(source.tileUrl(grid.zoom, x, y))
                                    if (data != null) {
                                        TileProvider.saveFile(data, file)
                                        existingTiles++
                                    } else {
                                        preloadErrors++
                                    }
                                } finally {
                                    semaphore.release()
                                }
                            }
                        }
                    }
                }
            } finally {
                downloading = false
            }
        }
        return true
    }

    /** Cancels the download and counts the cached tiles again. */
    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        downloading = false
        countExisting()
    }
}

