/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.Http
import de.elbe5.pureosmmaps.data.StatusManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * All settings related to tile sources: the available base maps and
 * overlays, the selected base map and which overlays are shown
 * ([TileSource.active]). The selected base map is saved by name.
 */
object MapSources {

    private const val STORE_KEY = "mapSources"

    val osmSource = TileSource("osm", "OpenStreetMap", "https://tile.openstreetmap.org/{z}/{x}/{y}.png")
    val elbe5TopoSource = TileSource("elbe5Topo", "Elbe5 Topo", "https://tiles.elbe5.de/topo/{z}/{x}/{y}.png")
    val openTopoSource = TileSource("openTopo", "Open Topomap", "https://a.tile.opentopomap.org/{z}/{x}/{y}.png")
    val waymarkedTrailsSource = TileSource("waymarkedTrails", "Waymarked Trails", "https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png")
    val hikingTrailsSource = TileSource("hikingTrails", "Hiking Trails", "https://tiles.elbe5.de/hiking/{z}/{x}/{y}.png")

    val defaultSources get() = listOf(osmSource, elbe5TopoSource, openTopoSource)
    val defaultOverlaySources get() = listOf(waymarkedTrailsSource, hikingTrailsSource)

    /** The fallback source. It cannot be removed from [tileSources]. */
    val defaultTileSource = osmSource

    /** The available base maps. */
    var tileSources by mutableStateOf(defaultSources)
        private set
    /** The available overlays, in drawing order. */
    var overlaySources by mutableStateOf(defaultOverlaySources)
        private set
    /** The selected base map. */
    var tileSource by mutableStateOf(defaultTileSource)
        private set

    /** The overlays the map draws: those that are active, in drawing order. */
    val activeOverlaySources: List<TileSource> get() = overlaySources.filter { it.active }

    /** Loads the saved sources, if there are any. Called at app start. */
    fun load() {
        val json = StatusManager.getJson(STORE_KEY)
        if (json != null) {
            tileSources = json.optJSONArray("tileSources")?.toSources() ?: defaultSources
            overlaySources = json.optJSONArray("overlaySources")?.toSources() ?: defaultOverlaySources
            val name = json.optString("tileSource")
            tileSource = tileSources.firstOrNull { it.name == name } ?: defaultTileSource
        }
        assertTileDirs()
    }

    private fun JSONArray.toSources(): List<TileSource> {
        val list = mutableListOf<TileSource>()
        for (i in 0 until length()) {
            try {
                list.add(TileSource.fromJson(getJSONObject(i)))
            } catch (_: Exception) {
            }
        }
        return list
    }

    /** Returns whether the URL delivers a non-empty response with status 200. */
    suspend fun checkURL(url: String): Boolean {
        return try {
            val response = Http.get(url, 10_000)
            response.statusCode == 200 && response.body.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun assertTileDirs() {
        tileSources.forEach { it.assertTileDir() }
        overlaySources.forEach { it.assertTileDir() }
    }

    /**
     * Creates a [TileSource.name] for a new source from its display name.
     * Only ASCII letters and digits are kept, in lowercase. A number is
     * appended if the name is already used.
     */
    fun uniqueSourceName(displayName: String): String {
        var base = displayName.lowercase().filter { it.code < 128 && it.isLetterOrDigit() }
        if (base.isEmpty()) base = "source"
        val usedNames = (tileSources + overlaySources).map { it.name.lowercase() }.toSet()
        var name = base
        var number = 2
        while (usedNames.contains(name)) {
            name = "$base$number"
            number++
        }
        return name
    }

    fun addTileSource(source: TileSource) {
        tileSources = tileSources + source
        save()
    }

    fun addOverlaySource(source: TileSource) {
        overlaySources = overlaySources + source
        save()
        if (source.active) MapStatus.updateTiles()
    }

    /** Removes a base map and its cached tiles. The default source cannot be removed. */
    fun removeTileSource(source: TileSource): Boolean {
        if (source == defaultTileSource || !tileSources.contains(source)) return false
        tileSources = tileSources - source
        source.removeTileDir()
        val wasSelected = tileSource == source
        if (wasSelected) tileSource = defaultTileSource
        save()
        if (wasSelected) MapStatus.updateTiles()
        return true
    }

    fun removeOverlaySource(source: TileSource): Boolean {
        if (!overlaySources.contains(source)) return false
        overlaySources = overlaySources - source
        source.removeTileDir()
        save()
        if (source.active) MapStatus.updateTiles()
        return true
    }

    fun selectTileSource(source: TileSource) {
        tileSource = source
        save()
        MapStatus.updateTiles()
    }

    fun activateOverlay(source: TileSource, active: Boolean) {
        source.active = active
        save()
        MapStatus.updateTiles()
    }

    fun save() {
        assertTileDirs()
        val json = JSONObject()
        json.put("tileSources", JSONArray().apply { tileSources.forEach { put(it.toJson()) } })
        json.put("overlaySources", JSONArray().apply { overlaySources.forEach { put(it.toJson()) } })
        json.put("tileSource", tileSource.name)
        StatusManager.saveJson(STORE_KEY, json)
    }
}
