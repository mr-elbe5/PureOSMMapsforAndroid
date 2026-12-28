/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.location.LocationService
import de.elbe5.pureosmmaps.map.LocationDistance
import de.elbe5.pureosmmaps.map.MapDefaults
import de.elbe5.pureosmmaps.track.TrackpointInterval
import org.json.JSONObject

/** The user settings, saved with [StatusManager] under [STORE_KEY]. */
object Settings {

    private const val STORE_KEY = "settings"

    var followLocation by mutableStateOf(false)
    var showCurrentLocation by mutableStateOf(true)
    var showDirection by mutableStateOf(true)
    var countTrackpoints by mutableStateOf(true)
    var trackpointInterval by mutableStateOf(MapDefaults.defaultTrackpointMinInterval)
    private var _distanceFilter by mutableStateOf(MapDefaults.defaultDistanceFilter)
    var distanceFilter: LocationDistance
        get() = _distanceFilter
        set(value) {
            _distanceFilter = value
            LocationService.updateDistanceFilter()
        }
    var showCenterButton by mutableStateOf(false)
    var maxSearchResults by mutableIntStateOf(MapDefaults.defaultMaxSearchResults)

    fun load() {
        val json = StatusManager.getJson(STORE_KEY) ?: return
        followLocation = json.optBoolean("followLocation", false)
        showDirection = json.optBoolean("showDirection", true)
        showCurrentLocation = json.optBoolean("showCurrentLocation", true)
        countTrackpoints = json.optBoolean("countTrackpoints", true)
        trackpointInterval = TrackpointInterval.fromRaw(json.optString("trackpointInterval"))
            ?: TrackpointInterval.SHORT
        _distanceFilter = LocationDistance.fromRaw(json.optString("distanceFilter"))
            ?: MapDefaults.defaultDistanceFilter
        showCenterButton = json.optBoolean("showCenterButton", false)
        maxSearchResults = json.optInt("maxSearchResults", MapDefaults.defaultMaxSearchResults)
    }

    fun save() {
        val json = JSONObject()
        json.put("followLocation", followLocation)
        json.put("showDirection", showDirection)
        json.put("showCurrentLocation", showCurrentLocation)
        json.put("countTrackpoints", countTrackpoints)
        json.put("trackpointInterval", trackpointInterval.raw)
        json.put("distanceFilter", distanceFilter.raw)
        json.put("showCenterButton", showCenterButton)
        json.put("maxSearchResults", maxSearchResults)
        StatusManager.saveJson(STORE_KEY, json)
    }
}
