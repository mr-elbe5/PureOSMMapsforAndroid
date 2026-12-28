/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.search

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.DRect
import de.elbe5.pureosmmaps.data.Http
import de.elbe5.pureosmmaps.data.StatusManager
import de.elbe5.pureosmmaps.map.ElevationProvider
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.map.World
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

/** Place search and reverse geocoding with Nominatim (https://nominatim.org). */
object Nominatim {

    private const val NEARBY_DIFF = 0.5

    class Place(
        val placeId: Long,
        val displayName: String,
        val coordinate: Coordinate?,
        /** minLat, maxLat, minLon, maxLon */
        val boundingBox: List<Double>?,
    ) {
        var distance = 0.0

        /** The bounding box in world coordinates, if there is one. */
        val mapRect: DRect?
            get() {
                val bb = boundingBox ?: return null
                if (bb.size != 4) return null
                val topLeft = World.worldPoint(Coordinate(bb[1], bb[2]))
                val bottomRight = World.worldPoint(Coordinate(bb[0], bb[3]))
                return DRect(topLeft.x, topLeft.y, bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
            }
    }

    class Address(
        val postcode: String?, val city: String?, val town: String?, val village: String?,
        val hamlet: String?, val road: String?, val houseNumber: String?,
    ) {
        fun getAddressCity() = listOfNotNull(postcode, city ?: town ?: village ?: hamlet).joinToString(" ")
        fun getAddressStreet() = listOfNotNull(road, houseNumber).joinToString(" ")
    }

    class LocationData(val coordinate: Coordinate, val address: Address, val altitude: Int?)

    /**
     * Searches places by name. With [nearby] only places within half a
     * degree of the map center are returned. Results are sorted by distance
     * from the map center.
     */
    suspend fun search(query: String, nearby: Boolean): List<Place> {
        val center = MapStatus.centerCoordinate
        val builder = Uri.parse("https://nominatim.openstreetmap.org/search").buildUpon()
            .appendQueryParameter("q", query)
            .appendQueryParameter("format", "jsonv2")
            .appendQueryParameter("limit", "40")
            .appendQueryParameter("polygon_text", "1")
        if (nearby) {
            builder.appendQueryParameter("viewbox",
                "${center.longitude - NEARBY_DIFF},${center.latitude + NEARBY_DIFF}," +
                        "${center.longitude + NEARBY_DIFF},${center.latitude - NEARBY_DIFF}")
            builder.appendQueryParameter("bounded", "1")
        }
        val response = Http.get(builder.build().toString(), 20_000)
        if (response.statusCode != 200) throw IOException("bad server response ${response.statusCode}")
        val array = JSONArray(String(response.body))
        val places = mutableListOf<Place>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val lat = obj.optString("lat").toDoubleOrNull()
            val lon = obj.optString("lon").toDoubleOrNull()
            val bb = obj.optJSONArray("boundingbox")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).toDoubleOrNull() }
            }
            val place = Place(obj.optLong("place_id"), obj.optString("display_name"),
                if (lat != null && lon != null) Coordinate(lat, lon) else null, bb)
            place.distance = place.coordinate?.distanceTo(center) ?: 0.0
            places.add(place)
        }
        return places.sortedBy { it.distance }
    }

    /** Looks up the address and the elevation of a coordinate. `null` on failure. */
    suspend fun lookupCoordinate(coordinate: Coordinate): LocationData? = coroutineScope {
        // start the elevation request now, so it runs while Nominatim answers
        val elevation = async { ElevationProvider.getElevation(coordinate.latitude, coordinate.longitude) }
        try {
            val url = Uri.parse("https://nominatim.openstreetmap.org/reverse").buildUpon()
                .appendQueryParameter("lat", coordinate.latitude.toString())
                .appendQueryParameter("lon", coordinate.longitude.toString())
                .appendQueryParameter("format", "jsonv2")
                .build().toString()
            val response = Http.get(url, 20_000)
            if (response.statusCode != 200) throw IOException("bad server response ${response.statusCode}")
            val json = JSONObject(String(response.body))
            // Nominatim reports failures like "Unable to geocode" with status 200
            if (json.has("error")) throw IOException(json.optString("error"))
            val a = json.optJSONObject("address") ?: JSONObject()
            fun s(key: String) = a.optString(key).ifEmpty { null }
            val address = Address(s("postcode"), s("city"), s("town"), s("village"),
                s("hamlet"), s("road"), s("house_number"))
            LocationData(coordinate, address, elevation.await()?.roundToInt())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Nominatim", "lookup failed: ${e.message}")
            elevation.cancel()
            null
        }
    }
}

/** The search text, saved between app starts, and the last results. */
object SearchStatus {

    private const val STORE_KEY = "searchStatus"

    var searchString by mutableStateOf("")
    var nearby by mutableStateOf(false)
    var searchResults by mutableStateOf<List<Nominatim.Place>>(emptyList())

    fun load() {
        val json = StatusManager.getJson(STORE_KEY) ?: return
        searchString = json.optString("searchString")
        nearby = json.optBoolean("nearby", false)
    }

    fun save() {
        val json = JSONObject()
        json.put("searchString", searchString)
        json.put("nearby", nearby)
        StatusManager.saveJson(STORE_KEY, json)
    }
}
