/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.Settings
import de.elbe5.pureosmmaps.data.StatusManager
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.map.World
import org.json.JSONArray
import org.json.JSONObject

/**
 * The route for navigation and control: the blueprint that a recorded track
 * can be compared with. There is only one route at a time.
 *
 * It is set from a track in the track list or imported from a GPX file in
 * the status view, saved with [StatusManager] under [STORE_KEY] on every
 * change, and loaded at app start. A visible route is drawn in orange below
 * the track being recorded, which is kept separately in [TrackRecorder].
 */
object Route {

    private const val STORE_KEY = "route"

    val trackpoints = mutableStateListOf<Trackpoint>()
    /** Whether the route is drawn on the map. */
    var isVisible by mutableStateOf(false)
    /** Horizontal length in meters. */
    var distance by mutableDoubleStateOf(0.0)
        private set
    /** Total climb in meters. */
    var upDistance by mutableDoubleStateOf(0.0)
        private set
    /** Total descent in meters. */
    var downDistance by mutableDoubleStateOf(0.0)
        private set

    val isEmpty get() = trackpoints.isEmpty()

    /** Loads the saved route if any, and shows it if it has points. */
    fun load() {
        val json = StatusManager.getJson(STORE_KEY) ?: return
        reset()
        try {
            json.optJSONArray("trackpoints")?.let { array ->
                trackpoints.addAll(List(array.length()) { Trackpoint.fromJson(array.getJSONObject(it)) })
            }
        } catch (e: Exception) {
            Log.w("Route", "could not read route: ${e.message}")
            return
        }
        distance = json.optDouble("distance", 0.0)
        upDistance = json.optDouble("upDistance", 0.0)
        downDistance = json.optDouble("downDistance", 0.0)
        isVisible = !isEmpty
    }

    fun save() {
        val json = JSONObject()
        json.put("trackpoints", JSONArray().apply { trackpoints.forEach { put(it.toJson()) } })
        json.put("isVisible", isVisible)
        json.put("distance", distance)
        json.put("upDistance", upDistance)
        json.put("downDistance", downDistance)
        StatusManager.saveJson(STORE_KEY, json)
    }

    /** Removes the route and its values. The caller saves. */
    fun reset() {
        trackpoints.clear()
        distance = 0.0
        upDistance = 0.0
        downDistance = 0.0
        isVisible = false
    }

    /**
     * Uses the points and values of a track as route, replacing the current
     * one, and shows it. The caller saves.
     */
    fun setTrack(track: Track) {
        reset()
        trackpoints.addAll(track.trackpoints)
        distance = track.distance
        upDistance = track.upDistance
        downDistance = track.downDistance
        isVisible = true
    }

    /**
     * Centers the map on the route and zooms so that it fits the view. Does
     * nothing if the route has no points.
     *
     * Turns off following the location, as dragging the map does. Otherwise
     * the next location fix, which always comes after the file picker was
     * closed, would move the map away from the route again.
     */
    fun moveMapToRoute() {
        val rect = trackpoints.boundingMapRect ?: return
        Settings.followLocation = false
        MapStatus.moveToCoordinateAtZoom(trackpoints.coordinateRegion.center,
            World.getZoomToFit(rect, MapStatus.viewSize))
    }
}
