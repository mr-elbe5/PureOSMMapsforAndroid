/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.elbe5.pureosmmaps.R
import de.elbe5.pureosmmaps.data.DPoint
import de.elbe5.pureosmmaps.data.Formats
import de.elbe5.pureosmmaps.data.NavigationDestination
import de.elbe5.pureosmmaps.data.NavigationModel
import de.elbe5.pureosmmaps.track.PreviewGeometry
import de.elbe5.pureosmmaps.track.Route
import de.elbe5.pureosmmaps.track.Track
import de.elbe5.pureosmmaps.track.TrackList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The list of saved tracks, with preview images and GPX import. */
@Composable
fun TrackListScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var trackToDelete by remember { mutableStateOf<Track?>(null) }
    val notImported = stringResource(R.string.trackNotImported)

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val track = loadGpxTrack(context, uri)
                if (track != null) {
                    TrackList.addTrack(track)
                    track.assertPreview()
                } else {
                    Toast.makeText(context, notImported, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    SubScreen(
        stringResource(R.string.tracks),
        scrollable = false,
        actions = {
            IconButton(onClick = {
                // GPX files often have no registered MIME type, so allow all files
                importLauncher.launch(arrayOf("*/*"))
            }) {
                Icon(AppIcons.import, stringResource(R.string.importTrack))
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(TrackList.tracks, key = { it.id }) { track ->
                TrackCard(track,
                    onExport = { exportTrack(context, track) },
                    onDelete = { trackToDelete = track })
                HorizontalDivider()
            }
        }
    }

    trackToDelete?.let { track ->
        AlertDialog(
            onDismissRequest = { trackToDelete = null },
            title = { Text(stringResource(R.string.reallyDeleteTrack)) },
            text = { Text(track.name) },
            confirmButton = {
                TextButton(onClick = {
                    TrackList.deleteTrack(track)
                    trackToDelete = null
                }) { Text(stringResource(R.string.yes), color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { trackToDelete = null }) { Text(stringResource(R.string.no)) } },
        )
    }
}

/** Reads a picked GPX file. `null` if it can't be read or has no trackpoints. */
internal suspend fun loadGpxTrack(context: Context, uri: Uri): Track? = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.openInputStream(uri)?.use { Track.loadFromGpx(it) }
    } catch (_: Exception) {
        null
    }
}

/** Shares the track as GPX file, e.g. to save it or send it to another app. */
private fun exportTrack(context: Context, track: Track) {
    val file = track.createGPXFile()
    if (file == null) {
        Toast.makeText(context, R.string.trackNotExported, Toast.LENGTH_LONG).show()
        return
    }
    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/gpx+xml"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, track.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.exportTrack)))
}

/** Loads the preview image of a track and reloads it when it changes. */
@Composable
private fun rememberPreview(track: Track): Bitmap? {
    var bitmap by remember(track.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(track.id) { track.assertPreview() }
    LaunchedEffect(track.id, track.previewExists, track.previewVersion) {
        bitmap = if (track.previewExists) track.loadPreview() else null
    }
    return bitmap
}

/** One track in the list: name, date, statistics, actions and preview image. */
@Composable
private fun TrackCard(track: Track, onExport: () -> Unit, onDelete: () -> Unit) {
    val preview = rememberPreview(track)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(track.name, fontWeight = FontWeight.SemiBold)
        Text(Formats.dateTimeString(track.startTime))
        ValueRow(stringResource(R.string.distance), "${track.distance.toInt()} m")
        ValueRow(stringResource(R.string.upHill), "${track.upDistance.toInt()} m")
        ValueRow(stringResource(R.string.downHill), "${track.downDistance.toInt()} m")
        ValueRow(stringResource(R.string.duration), track.durationString)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(Formats.dateString(track.startTime), modifier = Modifier.weight(1f))
            Row(modifier = Modifier.grayMenu()) {
                RoundIconButton(AppIcons.map, stringResource(R.string.showRoute)) { showOnMap(track) }
                RoundIconButton(AppIcons.edit, stringResource(R.string.editTrack)) {
                    NavigationModel.push(NavigationDestination.EditTrack(track))
                }
                RoundIconButton(AppIcons.export, stringResource(R.string.exportTrack)) { onExport() }
                RoundIconButton(AppIcons.delete, stringResource(R.string.delete)) { onDelete() }
            }
        }
        if (preview != null) {
            Image(preview.asImageBitmap(), contentDescription = track.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).padding(top = 8.dp))
        }
    }
}

/** Sets the track as route, moves the map to it, and returns to the map. */
private fun showOnMap(track: Track) {
    Route.setTrack(track)
    Route.save()
    Route.moveMapToRoute()
    NavigationModel.popToRoot()
}

/**
 * Edits a track: rename it, and cut off its start or end at a point marked
 * by tapping the preview. Changes are saved when leaving the screen.
 */
@Composable
fun EditTrackScreen(track: Track) {
    val scope = rememberCoroutineScope()
    var markedIndex by remember { mutableStateOf<Int?>(null) }
    var pendingCutBefore by remember { mutableStateOf<Boolean?>(null) }
    var isUpdatingPreview by remember { mutableStateOf(false) }
    // incremented after a cut, because the trackpoint list is not observable
    var cutVersion by remember { mutableIntStateOf(0) }
    val preview = rememberPreview(track)
    val geometry = remember(track.id, cutVersion) { PreviewGeometry.create(track.trackpoints) }

    DisposableEffect(track.id) {
        // persist edits when navigating back
        onDispose { TrackList.save() }
    }

    fun cut(before: Boolean) {
        val idx = markedIndex ?: return
        // the route holds a copy of the points, so check whether it was set from this track
        val routePoints = Route.trackpoints
        val isRoute = track.trackpoints.isNotEmpty() && routePoints.size == track.trackpoints.size &&
                routePoints.first() === track.trackpoints.first()
        if (!track.cutTrackpoints(idx, before)) return
        markedIndex = null
        cutVersion++
        if (isRoute) {
            Route.setTrack(track)
            Route.save()
        }
        TrackList.save()
        isUpdatingPreview = true
        scope.launch {
            track.recreatePreview()
            isUpdatingPreview = false
        }
    }

    SubScreen(stringResource(R.string.editTrack)) {
        OutlinedTextField(
            value = track.name,
            onValueChange = { track.name = it },
            label = { Text(stringResource(R.string.name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        key(cutVersion) {
            Text("${stringResource(R.string.distance)}: ${track.distance.toInt()} m", modifier = Modifier.padding(top = 10.dp))
            Text("${stringResource(R.string.duration)}: ${track.durationString}")
        }
        Text(stringResource(R.string.tapToMarkTrackpoint), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 10.dp))
        if (!isUpdatingPreview && preview != null && geometry != null) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                Image(preview.asImageBitmap(), contentDescription = track.name, contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize().pointerInput(geometry, cutVersion) {
                        detectTapGestures { offset ->
                            val scaleX = size.width / geometry.size.width
                            val scaleY = size.height / geometry.size.height
                            markedIndex = geometry.nearestTrackpointIndex(
                                DPoint(offset.x / scaleX, offset.y / scaleY), track.trackpoints)
                        }
                    })
                val idx = markedIndex
                if (idx != null && idx in track.trackpoints.indices) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val p = geometry.imagePoint(track.trackpoints[idx].coordinate)
                        val c = Offset((p.x * size.width / geometry.size.width).toFloat(),
                            (p.y * size.height / geometry.size.height).toFloat())
                        drawCircle(Color.Red, radius = 7.dp.toPx(), center = c)
                        drawCircle(Color.White, radius = 7.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        markedIndex?.let { idx ->
            // only an inner point can be cut at, so at least two points remain
            val canCut = !isUpdatingPreview && idx >= 1 && idx <= track.trackpoints.size - 2
            Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(onClick = { pendingCutBefore = true }, enabled = canCut) {
                    Text(stringResource(R.string.cutBefore))
                }
                OutlinedButton(onClick = { markedIndex = null }) { Text(stringResource(R.string.cancel)) }
                OutlinedButton(onClick = { pendingCutBefore = false }, enabled = canCut) {
                    Text(stringResource(R.string.cutAfter))
                }
            }
        }
    }

    pendingCutBefore?.let { before ->
        AlertDialog(
            onDismissRequest = { pendingCutBefore = null },
            text = { Text(stringResource(R.string.cutTrackpointsConfirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingCutBefore = null
                    cut(before)
                }) { Text(stringResource(if (before) R.string.cutBefore else R.string.cutAfter), color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { pendingCutBefore = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

