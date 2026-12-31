/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.elbe5.pureosmmaps.R
import de.elbe5.pureosmmaps.data.DSize
import de.elbe5.pureosmmaps.data.NavigationDestination
import de.elbe5.pureosmmaps.data.NavigationModel
import de.elbe5.pureosmmaps.data.Settings
import de.elbe5.pureosmmaps.location.LocationStatus
import de.elbe5.pureosmmaps.map.LocationDistance
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.map.MapViewModel
import de.elbe5.pureosmmaps.map.World
import de.elbe5.pureosmmaps.search.Nominatim
import de.elbe5.pureosmmaps.track.Route
import de.elbe5.pureosmmaps.track.TrackRecorder
import de.elbe5.pureosmmaps.track.Trackpoint
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TOP_MENU_HEIGHT = 44

/**
 * The main screen: the map with its overlays and controls.
 *
 * Layers from bottom to top: tiles and tracks ([MapCanvas]), the location
 * marker and the optional center button. On top: the zoom menu on the
 * right, the accuracy indicator, a button that centers the map on the
 * current location, the top menu, and at the bottom the attribution and
 * the status panel with the route and recording controls.
 */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var centerInfo by remember { mutableStateOf<String?>(null) }
    var isLoadingCenterInfo by remember { mutableStateOf(false) }
    val notFound = stringResource(R.string.addressNotFound)
    val altitudeLabel = stringResource(R.string.altitude)

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(modifier = Modifier.fillMaxSize().statusBarsPadding().background(MapBackground)) {
            MapCanvas()
            if (Settings.showCurrentLocation) {
                LocationMarker(modifier = Modifier.align(Alignment.Center))
            }
            if (Settings.showCenterButton) {
                RoundIconButton(
                    AppIcons.centerInfo, stringResource(R.string.mapCenter),
                    modifier = Modifier.align(Alignment.Center),
                    // only one lookup at a time (Nominatim allows 1 request per second)
                    enabled = !isLoadingCenterInfo,
                ) {
                    isLoadingCenterInfo = true
                    scope.launch {
                        centerInfo = getCenterInfo(altitudeLabel) ?: notFound
                        isLoadingCenterInfo = false
                    }
                }
            }
            RightMenu(modifier = Modifier.align(Alignment.CenterEnd).padding(end = 5.dp))
            AccuracyView(modifier = Modifier.align(Alignment.TopStart)
                .padding(start = 15.dp, top = (TOP_MENU_HEIGHT + 15).dp))
            RoundIconButton(AppIcons.center, null,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = (TOP_MENU_HEIGHT + 5).dp)) {
                Settings.followLocation = false
                MapStatus.moveToCurrentLocation()
            }
            TopMenu(modifier = Modifier.align(Alignment.TopStart))
            Column(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                ContribLabel { url -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                StatusView(modifier = Modifier.padding(5.dp))
            }
        }
    }

    centerInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { centerInfo = null },
            title = { Text(stringResource(R.string.mapCenter)) },
            text = { Text(info) },
            confirmButton = { TextButton(onClick = { centerInfo = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/**
 * Looks up the address and altitude of the map center: up to four lines
 * (place, street, coordinate, altitude). `null` if the lookup failed.
 */
private suspend fun getCenterInfo(altitudeLabel: String): String? {
    val info = Nominatim.lookupCoordinate(MapStatus.centerCoordinate) ?: return null
    val lines = mutableListOf(info.address.getAddressCity(), info.address.getAddressStreet(),
        info.coordinate.asShortString)
    info.altitude?.let { lines.add("$altitudeLabel: $it m") }
    return lines.filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { null }
}

/**
 * The tiles of all layers, the route and the recorded track, scaled
 * around the view center by the pinch magnification. Dragging moves the
 * map and turns off following the location; pinching magnifies it.
 */
@Composable
private fun MapCanvas() {
    val density = LocalDensity.current.density
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { MapStatus.updateViewSize(DSize(it.width / density.toDouble(), it.height / density.toDouble())) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var gestureZoom = 1.0
                    var magnifying = false
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (zoomChange != 1f) {
                            gestureZoom *= zoomChange
                            magnifying = true
                            MapStatus.updateMagnification(gestureZoom)
                        }
                        if (pan != Offset.Zero) {
                            Settings.followLocation = false
                            MapStatus.moveBy(pan.x / density.toDouble(), pan.y / density.toDouble())
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (magnifying) MapStatus.endMagnification()
                }
            }
    ) {
        // read the revision, so the canvas redraws when tiles change
        MapViewModel.revision
        val magnification = MapStatus.magnification.toFloat()
        val d = density.toDouble()
        val cx = size.width / 2
        val cy = size.height / 2
        val half = World.TILE_EXTENT / 2
        withTransform({ scale(magnification, magnification, pivot = center) }) {
            for (layer in MapViewModel.layers) {
                for (tile in layer.tiles) {
                    val image = tile.image ?: continue
                    val left = (cx + (tile.offsetX - half) * d).roundToInt()
                    val top = (cy + (tile.offsetY - half) * d).roundToInt()
                    val right = (cx + (tile.offsetX + half) * d).roundToInt()
                    val bottom = (cy + (tile.offsetY + half) * d).roundToInt()
                    drawImage(image, dstOffset = IntOffset(left, top), dstSize = IntSize(right - left, bottom - top),
                        filterQuality = FilterQuality.Low)
                }
            }
        }
        if (Route.isVisible && !Route.isEmpty) drawTrack(Route.trackpoints, Color(0xFFFF9500), density)
        if (TrackRecorder.trackpoints.isNotEmpty()) drawTrack(TrackRecorder.trackpoints, Color.Yellow, density)
    }
}

/** Draws a line through the trackpoints, relative to the map center. */
private fun DrawScope.drawTrack(trackpoints: List<Trackpoint>, color: Color, density: Float) {
    val downScale = MapStatus.downScale
    val factor = MapStatus.magnification * density
    val center = World.scaledPoint(MapStatus.centerCoordinate, downScale)
    val path = Path()
    trackpoints.forEachIndexed { i, tp ->
        val p = World.scaledPoint(tp.coordinate, downScale)
        val x = ((p.x - center.x) * factor + size.width / 2).toFloat()
        val y = ((p.y - center.y) * factor + size.height / 2).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width = 3 * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The current location: a blue circle and, if shown, a red direction triangle. */
@Composable
private fun LocationMarker(modifier: Modifier) {
    val offset = MapStatus.currentLocationOffset
    val magnification = MapStatus.magnification
    val density = LocalDensity.current.density
    val showDirection = Settings.showDirection
    val direction = LocationStatus.direction
    Canvas(
        modifier = modifier
            .offset {
                IntOffset((offset.width * magnification * density).roundToInt(),
                    (offset.height * magnification * density).roundToInt())
            }
            .size(30.dp)
    ) {
        drawCircle(Color.Blue, radius = 10.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
        drawCircle(Color.Blue, radius = 4.dp.toPx())
        if (showDirection) {
            val r = 15.dp.toPx()
            val a1 = Math.toRadians(direction - 15)
            val a2 = Math.toRadians(direction + 15)
            val path = Path().apply {
                moveTo(center.x, center.y)
                lineTo(center.x + r * sin(a1).toFloat(), center.y - r * cos(a1).toFloat())
                lineTo(center.x + r * sin(a2).toFloat(), center.y - r * cos(a2).toFloat())
                close()
            }
            drawPath(path, Color(1f, 0.2f, 0.2f))
        }
    }
}

/** Four dots that turn blue as the GPS accuracy gets better (100, 50, 20, 10 m). */
@Composable
private fun AccuracyView(modifier: Modifier) {
    val accuracy = LocationStatus.accuracy
    Row(modifier = modifier.width(50.dp).height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (level in listOf(LocationDistance.EXTRA_WIDE, LocationDistance.WIDE, LocationDistance.MEDIUM, LocationDistance.TIGHT)) {
            val good = accuracy >= 0 && accuracy < level.distance
            Box(modifier = Modifier.size(10.dp).background(if (good) Color.Blue else Color.White, CircleShape))
        }
    }
}

/** The black menu bar: search and tracks on the left; map settings, settings and help on the right. */
@Composable
private fun TopMenu(modifier: Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().height(TOP_MENU_HEIGHT.dp).background(Color.Black).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(AppIcons.search, stringResource(R.string.search), tint = Color.White) {
            NavigationModel.push(NavigationDestination.Search)
        }
        RoundIconButton(AppIcons.tracks, stringResource(R.string.tracks), tint = Color.White) {
            NavigationModel.push(NavigationDestination.TrackList)
        }
        Spacer(modifier = Modifier.weight(1f))
        RoundIconButton(AppIcons.map, stringResource(R.string.mapSettings), tint = Color.White) {
            NavigationModel.push(NavigationDestination.MapSettings)
        }
        RoundIconButton(AppIcons.settings, stringResource(R.string.settings), tint = Color.White) {
            NavigationModel.push(NavigationDestination.Settings)
        }
        RoundIconButton(AppIcons.info, stringResource(R.string.help_help), tint = Color.White) {
            NavigationModel.push(NavigationDestination.Help)
        }
    }
}

/** The vertical menu on the right: zoom in/out, reload tiles, toggle the center button. */
@Composable
private fun RightMenu(modifier: Modifier) {
    Column(
        modifier = modifier.grayMenu().padding(vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RoundIconButton(AppIcons.zoomIn, null) { MapStatus.zoomIn() }
        RoundIconButton(AppIcons.zoomOut, null) { MapStatus.zoomOut() }
        RoundIconButton(AppIcons.refresh, null) { MapStatus.refresh() }
        RoundIconButton(AppIcons.centerInfo, null) {
            Settings.showCenterButton = !Settings.showCenterButton
        }
    }
}

/**
 * The attribution line: "© OpenStreetMap contributors, elbe5". The
 * OpenStreetMap license requires it wherever map tiles are shown.
 */
@Composable
private fun ContribLabel(openUrl: (String) -> Unit) {
    val linkColor = Color(0xFF007AFF)
    Row(
        modifier = Modifier.fillMaxWidth().background(GrayMenuBackground, RoundedCornerShape(5.dp))
            .padding(end = 10.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Text("© ")
        Text("OpenStreetMap", color = linkColor,
            modifier = Modifier.clickable { openUrl("https://www.openstreetmap.org/copyright") })
        Text(stringResource(R.string.contributors))
        Text("elbe5", color = linkColor, modifier = Modifier.clickable { openUrl("https://www.elbe5.de") })
    }
}

/**
 * The status panel at the bottom: heading, altitude and two buttons that
 * expand the route row and the recording controls. Stopping asks whether to
 * save the track, dismiss it, or continue recording.
 */
@Composable
private fun StatusView(modifier: Modifier) {
    var showRouteStatus by rememberSaveable { mutableStateOf(false) }
    var showTrackStatus by rememberSaveable { mutableStateOf(false) }
    var showStoppingPopup by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<Int?>(null) }
    val recording = TrackRecorder.recording

    Column(
        modifier = modifier.fillMaxWidth()
            .background(Color.White.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            .padding(vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.compass, null, modifier = Modifier.padding(start = 10.dp, end = 4.dp))
            Text("${LocationStatus.direction.toInt()}°")
            Icon(AppIcons.altitude, null, modifier = Modifier.padding(start = 10.dp, end = 4.dp))
            Text("${LocationStatus.location.altitude.toInt()} m")
            Spacer(modifier = Modifier.weight(1f))
            RoundIconButton(AppIcons.route, stringResource(R.string.route), modifier = Modifier.padding(end = 5.dp)) {
                showRouteStatus = !showRouteStatus
            }
            RoundIconButton(if (recording) AppIcons.recording else AppIcons.notRecording,
                stringResource(R.string.trackRecording), modifier = Modifier.padding(end = 5.dp)) {
                showTrackStatus = !showTrackStatus
            }
        }
        if (showRouteStatus) RouteRow()
        if (showTrackStatus) {
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${stringResource(R.string.track)}:")
                    if (recording) {
                        TextButton(onClick = { showStoppingPopup = true }) { Text(stringResource(R.string.stop)) }
                    } else {
                        TextButton(onClick = { TrackRecorder.startRecording() }) { Text(stringResource(R.string.start)) }
                    }
                }
                if (recording) {
                    Text("${stringResource(R.string.duration)}: ${TrackRecorder.durationString}")
                    Text("${stringResource(R.string.distance)}: ${TrackRecorder.coveredDistance} m")
                    if (Settings.countTrackpoints) {
                        Text("${stringResource(R.string.trackpoints)}: ${TrackRecorder.trackpointCount}")
                    }
                }
            }
        }
    }

    if (showStoppingPopup) {
        AlertDialog(
            onDismissRequest = { showStoppingPopup = false },
            title = { Text(stringResource(R.string.trackRecording)) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        showStoppingPopup = false
                        if (TrackRecorder.saveTrack()) {
                            // the next recording starts a new track
                            TrackRecorder.reset()
                            resultMessage = R.string.trackSaved
                        } else {
                            resultMessage = R.string.trackNotSaved
                        }
                    }) { Text(stringResource(R.string.saveTrack)) }
                    TextButton(onClick = {
                        showStoppingPopup = false
                        TrackRecorder.reset()
                    }) { Text(stringResource(R.string.dismissTrack), color = Color.Red) }
                    TextButton(onClick = { showStoppingPopup = false }) { Text(stringResource(R.string.back)) }
                }
            },
        )
    }
    resultMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { resultMessage = null },
            title = { Text(stringResource(message)) },
            confirmButton = { TextButton(onClick = { resultMessage = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/**
 * The route row: the length, climb and descent of the [Route], and buttons to
 * show or hide it (showing also moves the map to it), unload it, and import a
 * GPX file as route. The file is not added to the track list.
 */
@Composable
private fun RouteRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val track = loadGpxTrack(context, uri)
                if (track != null) {
                    Route.setTrack(track)
                    Route.save()
                    Route.moveMapToRoute()
                } else {
                    Toast.makeText(context, R.string.trackNotImported, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Row(modifier = Modifier.padding(start = 10.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        // wraps on narrow screens
        FlowRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${stringResource(R.string.route)}:")
            if (!Route.isEmpty) {
                RouteValue(Route.distance, AppIcons.distance, R.string.distance)
                RouteValue(Route.upDistance, AppIcons.upHill, R.string.upHill)
                RouteValue(Route.downDistance, AppIcons.downHill, R.string.downHill)
            }
        }
        if (!Route.isEmpty) {
            RoundIconButton(if (Route.isVisible) AppIcons.hideRoute else AppIcons.showRoute,
                stringResource(if (Route.isVisible) R.string.hideRoute else R.string.showRoute)) {
                Route.isVisible = !Route.isVisible
                if (Route.isVisible) Route.moveMapToRoute()
                Route.save()
            }
            RoundIconButton(AppIcons.delete, stringResource(R.string.unloadRoute), tint = Color.Red) {
                Route.reset()
                Route.save()
            }
        }
        RoundIconButton(AppIcons.import, stringResource(R.string.loadRoute)) {
            // GPX files often have no registered MIME type, so allow all files
            importLauncher.launch(arrayOf("*/*"))
        }
    }
}

/** A value of the route in meters with its icon. */
@Composable
private fun RouteValue(value: Double, icon: ImageVector, description: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${value.toInt()} m")
        Icon(icon, stringResource(description), modifier = Modifier.size(18.dp))
    }
}
