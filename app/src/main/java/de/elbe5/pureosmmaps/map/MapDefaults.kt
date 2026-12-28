/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.map

import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.location.LocationStatus
import de.elbe5.pureosmmaps.track.TrackpointInterval

/** App-wide default values and constants for the map, tracking and search. */
object MapDefaults {
    /** URL template for [ElevationProvider]. `{lat}` and `{lon}` are replaced by the coordinate. */
    const val ELBE5_ELEVATION_URL = "https://gdalserver.elbe5.de/elevation?latitude={lat}&longitude={lon}"

    val defaultTrackpointMinInterval = TrackpointInterval.SHORT
    val defaultDistanceFilter = LocationDistance.GPS
    const val defaultMaxSearchResults = 5

    /** Map center used before the first location fix or saved map state. */
    val startCoordinate = Coordinate(47.42, 10.98)
    /** Zoom level used when no map state has been saved. */
    var startZoom = 14
}

/**
 * The minimum distance between two recorded locations, used as a distance
 * filter for location updates. Apart from [GPS], [raw] is the distance in meters.
 */
enum class LocationDistance(val raw: String) {
    /** Uses the current horizontal GPS accuracy as the distance. */
    GPS("gpsAccuracy"),
    TIGHT("10"),
    MEDIUM("20"),
    WIDE("50"),
    EXTRA_WIDE("100");

    /** The distance in meters. For [GPS] the accuracy of the latest location. */
    val distance: Double
        get() = if (this == GPS) LocationStatus.location.horizontalAccuracy.coerceAtLeast(0.0)
        else raw.toDoubleOrNull() ?: Double.POSITIVE_INFINITY

    companion object {
        fun fromRaw(raw: String?) = entries.firstOrNull { it.raw == raw }
    }
}
