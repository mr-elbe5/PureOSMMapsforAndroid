/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import android.util.Log
import de.elbe5.pureosmmaps.data.BasePaths
import de.elbe5.pureosmmaps.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * Loads map tile images and manages the on-disk tile cache, cache first:
 * a tile is read from the file system if present, otherwise it is
 * downloaded and written to the cache for later (offline) use.
 *
 * Cache layout: `files/tiles/<tileSource.name>/<zoom>-<x>-<y>.png`
 */
object TileProvider {

    /** Returns the image data for a tile, preferring the local cache. */
    suspend fun loadData(file: File, tileUrl: String): ByteArray? {
        val cached = withContext(Dispatchers.IO) {
            if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
        }
        if (cached != null) return cached
        val data = fetch(tileUrl) ?: return null
        saveFile(data, file)
        return data
    }

    /**
     * Downloads a tile and retries on errors that may be temporary:
     * 200 returns the data, 4xx is permanent, anything else is retried after
     * one second, up to three attempts. The data is not cached.
     */
    suspend fun fetch(url: String, tries: Int = 1): ByteArray? {
        try {
            val response = Http.get(url, 20_000)
            if (response.statusCode == 200) return response.body
            if (response.statusCode in 400..499) {
                Log.w("TileProvider", "loading tile from $url failed: ${response.statusCode}")
                return null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TileProvider", "failed: ${e.message}")
        }
        if (tries >= 3) return null
        delay(1000)
        return fetch(url, tries + 1)
    }

    /** Writes tile data to the cache, atomically, creating missing directories. */
    suspend fun saveFile(data: ByteArray, file: File) = withContext(Dispatchers.IO) {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeBytes(data)
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: Exception) {
            Log.w("TileProvider", "saving tile: ${e.message}")
        }
    }

    /** Deletes the whole tile cache and creates empty directories for the current sources. */
    fun resetTileDirectories() {
        BasePaths.tileDir.deleteRecursively()
        BasePaths.tileDir.mkdirs()
        MapSources.assertTileDirs()
    }
}

/** Looks up the terrain elevation for a coordinate from the Elbe5 elevation server. */
object ElevationProvider {

    /** Returns the elevation in meters, or `null` on any failure. */
    suspend fun getElevation(latitude: Double, longitude: Double): Double? {
        val url = MapDefaults.ELBE5_ELEVATION_URL
            .replace("{lat}", latitude.toString())
            .replace("{lon}", longitude.toString())
        return try {
            val response = Http.get(url, 5_000)
            if (response.statusCode == 200) String(response.body).trim().toDoubleOrNull() else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ElevationProvider", "getting elevation failed: ${e.message}")
            null
        }
    }
}
