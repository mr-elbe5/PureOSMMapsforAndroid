/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.Formats
import de.elbe5.pureosmmaps.data.Settings
import de.elbe5.pureosmmaps.location.Loc
import de.elbe5.pureosmmaps.map.LocationDistance
import kotlin.math.abs

/** The track that is shown on the map, e.g. a saved track or the one being recorded. */
object VisibleTrack {

    val trackpoints = mutableStateListOf<Trackpoint>()

    fun reset() {
        trackpoints.clear()
    }

    fun setTrack(track: Track) {
        trackpoints.clear()
        trackpoints.addAll(track.trackpoints)
    }

    fun addTrackpoint(trackpoint: Trackpoint) {
        trackpoints.add(trackpoint)
    }
}

/**
 * Records a track from location updates. A new trackpoint is added only if
 * the minimum time ([Settings.trackpointInterval]) has passed and the
 * position moved at least the minimum distance ([Settings.distanceFilter]).
 */
object TrackRecorder {

    val trackpoints = mutableStateListOf<Trackpoint>()
    var recording by mutableStateOf(false)
        private set
    var coveredDistance by mutableIntStateOf(0)
        private set
    var coveredAltitude by mutableIntStateOf(0)
        private set
    var trackpointCount by mutableIntStateOf(0)
        private set

    private var lastCoordinate = Coordinate.ZERO
    private var lastAltitude = 0.0
    private var uphill = 0.0
    private var downhill = 0.0

    private val startTime get() = trackpoints.firstOrNull()?.timestamp ?: System.currentTimeMillis()
    private val endTime get() = trackpoints.lastOrNull()?.timestamp ?: System.currentTimeMillis()
    val durationString get() = Formats.durationString((endTime - startTime) / 1000)

    fun startRecording() {
        if (trackpoints.isEmpty()) VisibleTrack.reset()
        recording = true
        Settings.followLocation = true
        TrackingService.start()
    }

    fun stopRecording() {
        recording = false
        TrackingService.stop()
    }

    fun reset() {
        trackpoints.clear()
        stopRecording()
        coveredDistance = 0
        coveredAltitude = 0
        trackpointCount = 0
        lastCoordinate = Coordinate.ZERO
        lastAltitude = 0.0
        uphill = 0.0
        downhill = 0.0
    }

    fun locationChanged(location: Loc) {
        addTrackpoint(location)?.let { VisibleTrack.addTrackpoint(it) }
    }

    private fun addTrackpoint(location: Loc): Trackpoint? {
        val tp = Trackpoint(location)
        if (trackpoints.isEmpty()) {
            trackpoints.add(tp)
            lastCoordinate = location.coordinate
            lastAltitude = location.altitude
            Log.d("TrackRecorder", "starting track at ${tp.coordinate.debugString}")
            coveredDistance = 0
            coveredAltitude = 0
            trackpointCount = 1
            return tp
        }
        val previous = trackpoints.last()
        // check time interval
        val prevTimestamp = previous.timestamp
        val timestamp = tp.timestamp
        if (prevTimestamp != null && timestamp != null) {
            if ((timestamp - prevTimestamp) / 1000.0 < Settings.trackpointInterval.interval) return null
        }
        // check distance
        val horizontalDiff = lastCoordinate.distanceTo(tp.coordinate)
        val minDistance = if (Settings.distanceFilter == LocationDistance.GPS) location.horizontalAccuracy
        else Settings.distanceFilter.distance
        if (location.horizontalAccuracy >= 0 && horizontalDiff < minDistance) return null
        lastCoordinate = location.coordinate
        trackpoints.add(tp)
        coveredDistance += horizontalDiff.toInt()
        // uphill and downhill, only if the change exceeds the vertical accuracy
        tp.altitude?.let { tpAlt ->
            val verticalDiff = tpAlt - lastAltitude
            if (location.verticalAccuracy >= 0 && abs(verticalDiff) >= location.verticalAccuracy) {
                if (verticalDiff >= 0) uphill += verticalDiff else downhill += abs(verticalDiff)
                lastAltitude = tpAlt
                coveredAltitude = uphill.toInt()
            }
        }
        trackpointCount = trackpoints.size
        return tp
    }

    /** Stops recording and saves the recorded points as a new track. */
    fun saveTrack(): Boolean {
        stopRecording()
        if (trackpoints.isEmpty()) return false
        val track = Track()
        track.setTrackpoints(trackpoints)
        TrackList.addTrack(track)
        track.assertPreview()
        return true
    }
}
