/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.data

import de.elbe5.pureosmmaps.PureOSMMapsApp
import de.elbe5.pureosmmaps.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/** A geographic coordinate in degrees (corresponds to `CLLocationCoordinate2D`). */
data class Coordinate(val latitude: Double, val longitude: Double) {

    companion object {
        val ZERO = Coordinate(0.0, 0.0)
        private const val EQUATOR_METERS = 40075017.0
        private const val CIRCLE_METERS = 40007863.0
        private const val EQUATOR_METERS_PER_DEGREE = EQUATOR_METERS / 360
        private const val CIRCLE_METERS_PER_DEGREE = CIRCLE_METERS / 360
        private const val DEGREE_TO_RAD = Math.PI / 180
    }

    /** An approximate distance in meters, good enough for short distances. */
    fun distanceTo(other: Coordinate): Double {
        val lat = (latitude + other.latitude) / 2
        val lonMetersPerDegree = EQUATOR_METERS_PER_DEGREE * cos(lat * DEGREE_TO_RAD)
        val latDelta = abs(latitude - other.latitude)
        val lonDelta = abs(longitude - other.longitude)
        return sqrt((latDelta * CIRCLE_METERS_PER_DEGREE).pow(2) + (lonDelta * lonMetersPerDegree).pow(2))
    }

    /** E.g. `47.4200° N, 10.9800° E`. */
    val asShortString: String
        get() {
            val latitudeText = PureOSMMapsApp.str(if (latitude > 0) R.string.northShort else R.string.southShort)
            val longitudeText = PureOSMMapsApp.str(if (longitude > 0) R.string.eastShort else R.string.westShort)
            return String.format(Locale.US, "%.04f", abs(latitude)) + "° " + latitudeText + ", " +
                    String.format(Locale.US, "%.04f", abs(longitude)) + "° " + longitudeText
        }

    val debugString: String
        get() = String.format(Locale.US, "lat: %.7f, lon: %.7f", latitude, longitude)
}

/** A point in double precision. World coordinates exceed the precision of `Float`. */
data class DPoint(val x: Double, val y: Double) {
    companion object {
        val ZERO = DPoint(0.0, 0.0)
    }
}

data class DSize(val width: Double, val height: Double) {
    companion object {
        val ZERO = DSize(0.0, 0.0)
    }
}

data class DRect(val x: Double, val y: Double, val width: Double, val height: Double) {
    val minX get() = x
    val minY get() = y
    val maxX get() = x + width
    val maxY get() = y + height
    val center get() = DPoint(x + width / 2, y + height / 2)
    val isEmpty get() = width <= 0 || height <= 0
}
