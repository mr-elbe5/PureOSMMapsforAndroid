/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.DRect
import de.elbe5.pureosmmaps.data.Formats
import de.elbe5.pureosmmaps.location.Loc
import de.elbe5.pureosmmaps.map.CoordinateRegion
import de.elbe5.pureosmmaps.map.World
import org.json.JSONObject
import java.util.Locale

/**
 * A recorded point with optional altitude (meters) and timestamp
 * (milliseconds since 1970). A class, so points can be compared by identity.
 */
class Trackpoint(
    val latitude: Double,
    val longitude: Double,
    var altitude: Double? = null,
    var timestamp: Long? = null,
) {
    constructor(location: Loc) : this(
        location.latitude, location.longitude,
        if (location.hasAltitude) location.altitude else null, location.time)

    val coordinate get() = Coordinate(latitude, longitude)

    val gpxString: String
        get() {
            val sb = StringBuilder()
            sb.append(String.format(Locale.US, "<trkpt lat=\"%.7f\" lon=\"%.7f\">", latitude, longitude))
            altitude?.let { sb.append(String.format(Locale.US, "<ele>%.1f</ele>", it)) }
            timestamp?.let { sb.append("<time>${Formats.isoString(it)}</time>") }
            sb.append("</trkpt>\n")
            return sb.toString()
        }

    fun toJson() = JSONObject().apply {
        put("latitude", latitude)
        put("longitude", longitude)
        altitude?.let { put("altitude", it) }
        timestamp?.let { put("timestamp", it) }
    }

    companion object {
        fun fromJson(json: JSONObject) = Trackpoint(
            json.getDouble("latitude"),
            json.getDouble("longitude"),
            if (json.has("altitude")) json.getDouble("altitude") else null,
            if (json.has("timestamp")) json.getLong("timestamp") else null)
    }
}

/** The bounding box of the points, or an empty region for an empty list. */
val List<Trackpoint>.coordinateRegion: CoordinateRegion
    get() {
        if (isEmpty()) return CoordinateRegion()
        return CoordinateRegion(
            minOf { it.latitude }, maxOf { it.latitude },
            minOf { it.longitude }, maxOf { it.longitude })
    }

/** The bounding box in world coordinates, or `null` for an empty list. */
val List<Trackpoint>.boundingMapRect: DRect?
    get() {
        if (isEmpty()) return null
        val region = coordinateRegion
        val topLeft = World.worldPoint(Coordinate(region.maxLatitude, region.minLongitude))
        val bottomRight = World.worldPoint(Coordinate(region.minLatitude, region.maxLongitude))
        return DRect(topLeft.x, topLeft.y, bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
    }

/** The minimum time between two recorded trackpoints; [raw] is in seconds. */
enum class TrackpointInterval(val raw: String) {
    EXTRA_SHORT("5"),
    SHORT("10"),
    MEDIUM("20"),
    LONG("60"),
    EXTRA_LONG("300");

    val interval: Double get() = raw.toDoubleOrNull() ?: 0.0

    companion object {
        fun fromRaw(raw: String?) = entries.firstOrNull { it.raw == raw }
    }
}
