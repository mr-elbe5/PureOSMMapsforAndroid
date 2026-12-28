/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import de.elbe5.pureosmmaps.PureOSMMapsApp
import de.elbe5.pureosmmaps.data.Settings
import kotlin.math.abs

/**
 * Delivers location and heading updates to [LocationStatus].
 *
 * Uses the platform `LocationManager` with the GPS provider, and the network
 * provider for a quick first fix, so it works without Google Play Services.
 * Network fixes are ignored while GPS delivers.
 */
object LocationService : LocationListener, SensorEventListener {

    private const val TAG = "LocationService"
    private const val MIN_TIME_MS = 1000L
    /** Network fixes are ignored for this time after a GPS fix. */
    private const val GPS_PRIORITY_MS = 10_000L
    /** Minimum heading change in degrees to report. */
    private const val HEADING_FILTER = 5.0

    var running = false
        private set

    private var lastGpsFixTime = 0L
    private var headingRunning = false
    private var lastHeading = Double.NaN
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private val context: Context get() = PureOSMMapsApp.context
    private val locationManager get() = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sensorManager get() = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    val hasPermission: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    /** Starts location updates, and heading updates if they are shown. Needs the permission. */
    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission) {
            Log.d(TAG, "no location permission")
            return
        }
        Log.d(TAG, "starting location updates")
        val distance = Settings.distanceFilter.distance.toFloat()
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (locationManager.allProviders.contains(provider)) {
                try {
                    locationManager.requestLocationUpdates(provider, MIN_TIME_MS, distance, this, Looper.getMainLooper())
                } catch (e: Exception) {
                    Log.w(TAG, "could not start $provider: ${e.message}")
                }
            }
        }
        if (!running) {
            // show the last known position until the first fix arrives
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
                ?.let { LocationStatus.locationChanged(it.toLoc()) }
        }
        running = true
        if (Settings.showDirection) startHeading()
    }

    fun stop() {
        Log.d(TAG, "stopping location updates")
        locationManager.removeUpdates(this)
        stopHeading()
        running = false
    }

    /** Restarts the updates with the current distance filter. */
    fun updateDistanceFilter() {
        if (running) {
            locationManager.removeUpdates(this)
            running = false
            start()
        }
    }

    fun updateShowDirection() {
        if (Settings.showDirection && running) startHeading() else stopHeading()
    }

    private fun startHeading() {
        if (headingRunning) return
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        headingRunning = true
    }

    private fun stopHeading() {
        if (!headingRunning) return
        sensorManager.unregisterListener(this)
        headingRunning = false
    }

    // LocationListener

    override fun onLocationChanged(location: Location) {
        val now = System.currentTimeMillis()
        if (location.provider == LocationManager.GPS_PROVIDER) {
            lastGpsFixTime = now
        } else if (now - lastGpsFixTime < GPS_PRIORITY_MS) {
            return
        }
        LocationStatus.locationChanged(location.toLoc())
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    // SensorEventListener

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR || !Settings.showDirection) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientation)
        var heading = Math.toDegrees(orientation[0].toDouble())
        // magnetic to true north
        val loc = LocationStatus.location
        heading += GeomagneticField(loc.latitude.toFloat(), loc.longitude.toFloat(),
            loc.altitude.toFloat(), System.currentTimeMillis()).declination
        heading = (heading + 360) % 360
        if (!lastHeading.isNaN()) {
            val diff = abs(heading - lastHeading).let { if (it > 180) 360 - it else it }
            if (diff < HEADING_FILTER) return
        }
        lastHeading = heading
        LocationStatus.directionChanged(heading)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun Location.toLoc(): Loc {
        // prefer the altitude above mean sea level, if the device provides it
        var alt = altitude
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasMslAltitude()) {
            alt = mslAltitudeMeters
        }
        val vAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasVerticalAccuracy())
            verticalAccuracyMeters.toDouble() else -1.0
        return Loc(
            latitude = latitude,
            longitude = longitude,
            altitude = alt,
            hasAltitude = hasAltitude(),
            horizontalAccuracy = if (hasAccuracy()) accuracy.toDouble() else -1.0,
            verticalAccuracy = vAcc,
            time = time,
        )
    }
}
