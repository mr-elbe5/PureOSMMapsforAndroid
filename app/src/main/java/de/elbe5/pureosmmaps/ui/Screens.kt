/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.elbe5.pureosmmaps.R
import de.elbe5.pureosmmaps.data.NavigationModel
import de.elbe5.pureosmmaps.data.Settings
import de.elbe5.pureosmmaps.location.LocationService
import de.elbe5.pureosmmaps.map.LocationDistance
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.map.World
import de.elbe5.pureosmmaps.search.Nominatim
import de.elbe5.pureosmmaps.search.SearchStatus
import de.elbe5.pureosmmaps.track.TrackpointInterval
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * The place search: a text field and the list of results. Tapping a result
 * shows it on the map and returns to the main screen.
 */
@Composable
fun SearchScreen() {
    val scope = rememberCoroutineScope()

    fun search() {
        val query = SearchStatus.searchString
        if (query.isEmpty()) return
        SearchStatus.save()
        scope.launch {
            SearchStatus.searchResults = try {
                Nominatim.search(query, nearby = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    SubScreen(stringResource(R.string.search)) {
        OutlinedTextField(
            value = SearchStatus.searchString,
            onValueChange = { SearchStatus.searchString = it },
            label = { Text(stringResource(R.string.place)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { search() }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(10.dp)) {
            Text(stringResource(R.string.go))
        }
        for (result in SearchStatus.searchResults) {
            Text(
                result.displayName,
                color = Color(0xFF007AFF),
                modifier = Modifier.fillMaxWidth().padding(5.dp)
                    .background(Color(0.95f, 0.95f, 0.95f), RoundedCornerShape(10.dp))
                    .clickable { showResult(result) }
                    .padding(10.dp),
            )
        }
    }
}

/**
 * Centers the map on a place and returns to the main screen. If the place
 * has a bounding box, the zoom is set to fit it.
 */
private fun showResult(place: Nominatim.Place) {
    val coordinate = place.coordinate ?: return
    val rect = place.mapRect
    if (rect != null) {
        MapStatus.moveToCoordinateAtZoom(coordinate, World.getZoomToFit(rect, MapStatus.viewSize))
    } else {
        MapStatus.moveToCoordinate(coordinate)
    }
    NavigationModel.popToRoot()
}

/** The general settings. Every change is saved immediately. */
@Composable
fun SettingsScreen() {
    SubScreen(stringResource(R.string.settings)) {
        CheckboxRow(stringResource(R.string.showCurrentLocation), Settings.showCurrentLocation) {
            Settings.showCurrentLocation = it
            Settings.save()
        }
        CheckboxRow(stringResource(R.string.showDirection), Settings.showDirection) {
            Settings.showDirection = it
            Settings.save()
            LocationService.updateShowDirection()
        }
        CheckboxRow(stringResource(R.string.followLocation), Settings.followLocation) {
            Settings.followLocation = it
            Settings.save()
        }
        CheckboxRow(stringResource(R.string.countTrackpoints), Settings.countTrackpoints) {
            Settings.countTrackpoints = it
            Settings.save()
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(stringResource(R.string.trackpointInterval) + ":")
        SegmentedPicker(TrackpointInterval.entries, Settings.trackpointInterval, { "${it.raw}s" }) {
            Settings.trackpointInterval = it
            Settings.save()
        }
        Hint(stringResource(R.string.trackpointIntervalHint))
        Spacer(modifier = Modifier.height(10.dp))
        Text(stringResource(R.string.distanceFilter) + ":")
        val gpsLabel = stringResource(R.string.gpsAccuracy)
        SegmentedPicker(LocationDistance.entries, Settings.distanceFilter,
            { if (it == LocationDistance.GPS) gpsLabel else "${it.raw}m" }) {
            // the setter restarts the location updates with the new filter
            Settings.distanceFilter = it
            Settings.save()
        }
        Hint(stringResource(R.string.distanceFilterHint))
    }
}

/**
 * The help screen: the difference between tracks and routes, and each screen
 * area with its icons in the order they appear.
 */
@Composable
fun HelpScreen() {
    SubScreen(stringResource(R.string.help_help)) {
        HelpHeader(R.string.help_general)
        HelpText(R.string.help_generalText)
        HelpHeader(R.string.help_tracksAndRoutes)
        HelpText(R.string.help_tracksAndRoutesText)
        HelpHeader(R.string.help_topMenu)
        HelpLine(AppIcons.search, R.string.help_searchIcon)
        HelpLine(AppIcons.tracks, R.string.help_trackListIcon)
        HelpLine(AppIcons.map, R.string.help_mapIcon)
        HelpLine(AppIcons.settings, R.string.help_settingsIcon)
        HelpLine(AppIcons.info, R.string.help_infoIcon)
        HelpHeader(R.string.help_mapTop)
        HelpText(R.string.help_mapText)
        HelpLine(AppIcons.center, R.string.help_centerIcon)
        HelpLine(AppIcons.centerInfo, R.string.help_centerInfoIcon)
        HelpHeader(R.string.help_rightMenu)
        HelpLine(AppIcons.zoomIn, R.string.help_zoomIn)
        HelpLine(AppIcons.zoomOut, R.string.help_zoomOut)
        HelpLine(AppIcons.refresh, R.string.help_refreshMap)
        HelpLine(AppIcons.centerInfo, R.string.help_centerMarker)
        HelpHeader(R.string.help_statusView)
        HelpText(R.string.help_statusViewText)
        HelpLine(AppIcons.compass, R.string.help_compassIcon)
        HelpLine(AppIcons.altitude, R.string.help_altitude)
        HelpLine(AppIcons.route, R.string.help_openRoute)
        HelpLine(AppIcons.notRecording, R.string.help_openNotRecording)
        HelpLine(AppIcons.recording, R.string.help_openRecording)
        HelpHeader(R.string.help_routeRow)
        HelpText(R.string.help_routeRowText)
        HelpLine(AppIcons.distance, R.string.help_routeDistance)
        HelpLine(AppIcons.upHill, R.string.help_routeUpHill)
        HelpLine(AppIcons.downHill, R.string.help_routeDownHill)
        HelpLine(AppIcons.showRoute, R.string.help_showRouteIcon)
        HelpLine(AppIcons.hideRoute, R.string.help_hideRouteIcon)
        HelpLine(AppIcons.delete, R.string.help_unloadRouteIcon)
        HelpLine(AppIcons.import, R.string.help_importRouteIcon)
        HelpHeader(R.string.help_trackRecording)
        HelpText(R.string.help_trackRecordingText)
        HelpHeader(R.string.help_trackList)
        HelpText(R.string.help_trackListText)
        HelpLine(AppIcons.import, R.string.help_importTrackIcon)
        HelpLine(AppIcons.map, R.string.help_useAsRouteIcon)
        HelpLine(AppIcons.edit, R.string.help_editTrackIcon)
        HelpLine(AppIcons.export, R.string.help_exportTrackIcon)
        HelpLine(AppIcons.delete, R.string.help_deleteTrackIcon)
    }
}

@Composable
private fun HelpHeader(text: Int) {
    Header(stringResource(text), modifier = Modifier.padding(start = 10.dp))
}

@Composable
private fun HelpText(text: Int) {
    Text(stringResource(text), modifier = Modifier.padding(10.dp))
}

@Composable
private fun HelpLine(icon: ImageVector, text: Int) {
    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, modifier = Modifier.padding(end = 8.dp))
        Text(stringResource(text))
    }
}
