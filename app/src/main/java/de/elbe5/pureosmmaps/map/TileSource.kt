/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.BasePaths
import org.json.JSONObject
import java.io.File

/**
 * A tile server, defined by a URL template with `{z}`, `{x}` and `{y}`
 * placeholders. Its [name] is also the name of its cache directory.
 */
class TileSource(
    val name: String,
    val displayName: String,
    val templateUrl: String,
    active: Boolean = false,
) {
    /** For overlays: whether it is drawn over the base map. */
    var active by mutableStateOf(active)

    companion object {
        /**
         * Hosts whose tile usage policy forbids bulk downloading. The
         * OpenStreetMap policy (https://operations.osmfoundation.org/policies/tiles/)
         * does not allow preloading tiles for offline use.
         */
        val noPreloadHosts = listOf("openstreetmap.org")

        fun fromJson(json: JSONObject) = TileSource(
            json.getString("name"),
            json.getString("displayName"),
            json.getString("templateUrl"),
            json.optBoolean("active", false))
    }

    /** Whether tiles of this source may be preloaded (see [MapPreloader]). */
    val allowsPreload: Boolean
        get() {
            val host = Uri.parse(templateUrl).host?.lowercase() ?: return true
            return noPreloadHosts.none { host == it || host.endsWith(".$it") }
        }

    val tileDir: File get() = File(BasePaths.tileDir, name)

    fun tileUrl(zoom: Int, x: Int, y: Int) =
        templateUrl.replace("{z}", zoom.toString()).replace("{x}", x.toString()).replace("{y}", y.toString())

    fun tileFile(zoom: Int, x: Int, y: Int) = File(tileDir, "$zoom-$x-$y.png")

    fun assertTileDir() {
        if (!tileDir.exists()) tileDir.mkdirs()
    }

    fun removeTileDir() {
        tileDir.deleteRecursively()
    }

    fun toJson() = JSONObject().apply {
        put("name", name)
        put("displayName", displayName)
        put("templateUrl", templateUrl)
        put("active", active)
    }

    /** Two sources are equal if they have the same template URL and name. */
    override fun equals(other: Any?) =
        other is TileSource && other.templateUrl == templateUrl && other.name == name

    override fun hashCode() = name.hashCode()
}
