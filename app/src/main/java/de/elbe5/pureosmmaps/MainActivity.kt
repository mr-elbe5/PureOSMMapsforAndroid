/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import de.elbe5.pureosmmaps.data.NavigationDestination
import de.elbe5.pureosmmaps.data.NavigationModel
import de.elbe5.pureosmmaps.location.LocationService
import de.elbe5.pureosmmaps.track.TrackRecorder
import de.elbe5.pureosmmaps.ui.EditMapSourcesScreen
import de.elbe5.pureosmmaps.ui.EditTrackScreen
import de.elbe5.pureosmmaps.ui.HelpScreen
import de.elbe5.pureosmmaps.ui.MainScreen
import de.elbe5.pureosmmaps.ui.MapSettingsScreen
import de.elbe5.pureosmmaps.ui.SearchScreen
import de.elbe5.pureosmmaps.ui.SettingsScreen
import de.elbe5.pureosmmaps.ui.TrackListScreen
import de.elbe5.pureosmmaps.ui.theme.PureOSMMapsForAndroidTheme

/**
 * The only activity: a navigation stack with the map as root.
 *
 * - **Start:** asks for location access (and on Android 13+ for
 *   notifications, used while recording) and starts location updates.
 * - **Background:** saves all state. Location updates stop, unless a track
 *   is being recorded; then the foreground service keeps them running.
 * - **Foreground:** restarts location updates if they were stopped.
 */
class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (LocationService.hasPermission) {
                LocationService.start()
            } else if (result.isNotEmpty()) {
                Toast.makeText(this, R.string.locationPermissionMissing, Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestPermissions()
        setContent {
            PureOSMMapsForAndroidTheme {
                AppRoot()
            }
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf<String>()
        if (!LocationService.hasPermission) {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
            permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (permissions.isNotEmpty()) permissionLauncher.launch(permissions.toTypedArray())
    }

    override fun onStart() {
        super.onStart()
        if (!LocationService.running) LocationService.start()
    }

    override fun onStop() {
        super.onStop()
        PureOSMMapsApp.instance.saveAll()
        if (!TrackRecorder.recording) LocationService.stop()
    }

    @Composable
    private fun AppRoot() {
        val current = NavigationModel.current
        val dark = isSystemInDarkTheme()
        // light status bar icons on the black map menu, otherwise as the theme
        LaunchedEffect(current == null, dark) {
            val style = if (current == null || dark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            enableEdgeToEdge(statusBarStyle = style)
        }
        BackHandler(enabled = current != null) { NavigationModel.pop() }
        when (current) {
            null -> MainScreen()
            NavigationDestination.Search -> SearchScreen()
            NavigationDestination.TrackList -> TrackListScreen()
            is NavigationDestination.EditTrack -> EditTrackScreen(current.track)
            NavigationDestination.MapSettings -> MapSettingsScreen()
            NavigationDestination.EditMapSources -> EditMapSourcesScreen()
            NavigationDestination.Settings -> SettingsScreen()
            NavigationDestination.Help -> HelpScreen()
        }
    }
}
