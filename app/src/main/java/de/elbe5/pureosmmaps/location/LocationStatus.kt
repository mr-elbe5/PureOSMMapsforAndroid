/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.location

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.Settings
import de.elbe5.pureosmmaps.map.MapDefaults
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.track.TrackRecorder

/**
 * A location fix (corresponds to `CLLocation`). Accuracies are in meters,
 * negative if unknown. [time] is in milliseconds since 1970.
 */
data class Loc(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val hasAltitude: Boolean = false,
    val horizontalAccuracy: Double = -1.0,
    val verticalAccuracy: Double = -1.0,
    val time: Long = System.currentTimeMillis(),
) {
    val coordinate get() = Coordinate(latitude, longitude)
}

/** The latest location and heading, and what happens when they change. */
object LocationStatus {

    var location by mutableStateOf(
        Loc(MapDefaults.startCoordinate.latitude, MapDefaults.startCoordinate.longitude))
    /** The heading in degrees clockwise from true north. */
    var direction by mutableDoubleStateOf(0.0)

    val coordinate get() = location.coordinate
    val accuracy get() = location.horizontalAccuracy

    fun locationChanged(location: Loc) {
        this.location = location
        if (Settings.followLocation) {
            MapStatus.moveToCoordinate(coordinate)
        } else {
            MapStatus.updateCurrentLocationOffset()
        }
        if (TrackRecorder.recording) {
            TrackRecorder.locationChanged(location)
        }
    }

    fun directionChanged(direction: Double) {
        this.direction = direction
    }
}
