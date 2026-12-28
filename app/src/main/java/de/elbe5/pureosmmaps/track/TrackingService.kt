/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.elbe5.pureosmmaps.MainActivity
import de.elbe5.pureosmmaps.PureOSMMapsApp
import de.elbe5.pureosmmaps.R
import de.elbe5.pureosmmaps.location.LocationService

/**
 * A foreground service that runs while a track is recorded. It keeps the
 * app process and its location updates alive in the background; this is
 * the Android counterpart of background location updates on iOS.
 */
class TrackingService : Service() {

    companion object {
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 1

        fun start() {
            val context = PureOSMMapsApp.context
            if (!LocationService.hasPermission) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, TrackingService::class.java))
            } catch (e: Exception) {
                Log.w("TrackingService", "could not start: ${e.message}")
            }
        }

        fun stop() {
            val context = PureOSMMapsApp.context
            context.stopService(Intent(context, TrackingService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        } catch (e: Exception) {
            Log.w("TrackingService", "could not start foreground: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!LocationService.running) LocationService.start()
        return START_NOT_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID,
                getString(R.string.trackingNotificationChannel), NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val intent = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.trackRecording))
            .setContentText(getString(R.string.trackingNotificationText))
            .setContentIntent(intent)
            .setOngoing(true)
            .build()
    }
}
