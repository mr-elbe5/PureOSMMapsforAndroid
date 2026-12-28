/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.elbe5.pureosmmaps.R
import de.elbe5.pureosmmaps.data.NavigationDestination
import de.elbe5.pureosmmaps.data.NavigationModel
import de.elbe5.pureosmmaps.map.MapPreloader
import de.elbe5.pureosmmaps.map.MapSources
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.map.TileProvider
import de.elbe5.pureosmmaps.map.TileRegion
import de.elbe5.pureosmmaps.map.TileSource
import de.elbe5.pureosmmaps.map.World
import kotlinx.coroutines.launch

/** Choose the base map and overlays, preload tiles, or clear the tile cache. */
@Composable
fun MapSettingsScreen() {
    SubScreen(stringResource(R.string.mapSettings)) {
        Header(stringResource(R.string.tileSource) + ":")
        for (source in MapSources.tileSources) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { MapSources.selectTileSource(source) },
            ) {
                RadioButton(selected = source == MapSources.tileSource,
                    onClick = { MapSources.selectTileSource(source) })
                Text(source.displayName)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Header(stringResource(R.string.overlays) + ":")
        for (overlay in MapSources.overlaySources) {
            CheckboxRow(overlay.displayName, overlay.active) { MapSources.activateOverlay(overlay, it) }
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = { NavigationModel.push(NavigationDestination.EditMapSources) }) {
            Text(stringResource(R.string.editMapSources))
        }
        Spacer(modifier = Modifier.height(20.dp))
        Header(stringResource(R.string.preloadTiles))
        PreloadView()
        Spacer(modifier = Modifier.height(20.dp))
        TextButton(onClick = { TileProvider.resetTileDirectories() }) {
            Text(stringResource(R.string.clearMapTiles), color = Color.Red)
        }
    }
}

/**
 * Preloads the tiles of the visible map area from the minimum zoom up to a
 * chosen maximum zoom (8 to 16), for offline use.
 */
@Composable
private fun PreloadView() {
    val preloader = remember { MapPreloader() }
    var maxZoom by rememberSaveable { mutableIntStateOf(8) }

    fun setTileGrid() {
        preloader.setTileRegion(TileRegion(MapStatus.coordinateRegion, World.MIN_ZOOM, maxZoom))
    }
    LaunchedEffect(maxZoom, MapSources.tileSource) { setTileGrid() }

    Text(stringResource(R.string.maxZoom) + ":")
    SegmentedPicker((8..16).toList(), maxZoom, { it.toString() }) { maxZoom = it }
    Spacer(modifier = Modifier.height(10.dp))
    Text(stringResource(R.string.allTiles) + ": " + preloader.allPreloadTiles)
    Text(stringResource(R.string.existingTiles) + ": " + preloader.existingTiles)
    Spacer(modifier = Modifier.height(10.dp))
    if (MapSources.tileSource.allowsPreload) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { preloader.startDownload() }, enabled = !preloader.downloading) {
                Text(stringResource(R.string.startPreload))
            }
            OutlinedButton(onClick = { preloader.cancelDownload() }, enabled = preloader.downloading) {
                Text(stringResource(R.string.cancelPreload))
            }
            if (preloader.downloading) CircularProgressIndicator(modifier = Modifier.padding(4.dp))
        }
    } else {
        Hint(stringResource(R.string.preloadNotAllowed))
    }
}

private const val TILE_PATH_TEMPLATE = "/{z}/{x}/{y}.png"

/** Removes the template part and trailing slashes from an entered URL. */
private fun normalizedBaseUrl(input: String): String {
    var url = input.trim().removeSuffix(TILE_PATH_TEMPLATE)
    while (url.endsWith("/")) url = url.dropLast(1)
    return url
}

/**
 * Add or remove base maps and overlays. A new source is added only if its
 * server delivers the tile 0/0/0.
 */
@Composable
fun EditMapSourcesScreen() {
    val scope = rememberCoroutineScope()
    var newTileSource by rememberSaveable { mutableStateOf("") }
    var newTileSourceName by rememberSaveable { mutableStateOf("") }
    var newOverlaySource by rememberSaveable { mutableStateOf("") }
    var newOverlaySourceName by rememberSaveable { mutableStateOf("") }
    var isChecking by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<Int?>(null) }

    fun addSource(overlay: Boolean) {
        val displayName = (if (overlay) newOverlaySourceName else newTileSourceName).trim()
        val baseUrl = normalizedBaseUrl(if (overlay) newOverlaySource else newTileSource)
        if (displayName.isEmpty()) {
            addError = R.string.sourceNameMissing
            return
        }
        if (baseUrl.isEmpty() || !(baseUrl.startsWith("http://") || baseUrl.startsWith("https://"))) {
            addError = R.string.sourceUrlInvalid
            return
        }
        isChecking = true
        scope.launch {
            val reachable = MapSources.checkURL("$baseUrl/0/0/0.png")
            isChecking = false
            if (!reachable) {
                addError = R.string.sourceUrlInvalid
                return@launch
            }
            val source = TileSource(MapSources.uniqueSourceName(displayName), displayName, baseUrl + TILE_PATH_TEMPLATE)
            if (overlay) {
                MapSources.addOverlaySource(source)
                newOverlaySource = ""
                newOverlaySourceName = ""
            } else {
                MapSources.addTileSource(source)
                newTileSource = ""
                newTileSourceName = ""
            }
        }
    }

    SubScreen(stringResource(R.string.editMapSources)) {
        Header(stringResource(R.string.mapSources) + ":")
        for (source in MapSources.tileSources) {
            SourceRow(source, removable = source != MapSources.defaultTileSource) { MapSources.removeTileSource(source) }
        }
        Header(stringResource(R.string.newTemplate))
        NewSourceFields(newTileSource, { newTileSource = it }, newTileSourceName, { newTileSourceName = it },
            stringResource(R.string.myTemplate))
        Button(onClick = { addSource(false) }, enabled = !isChecking) { Text(stringResource(R.string.addMapSource)) }
        Spacer(modifier = Modifier.height(20.dp))
        Header(stringResource(R.string.overlaySources) + ":")
        for (source in MapSources.overlaySources) {
            SourceRow(source, removable = true) { MapSources.removeOverlaySource(source) }
        }
        Header(stringResource(R.string.newOverlay))
        NewSourceFields(newOverlaySource, { newOverlaySource = it }, newOverlaySourceName, { newOverlaySourceName = it },
            stringResource(R.string.myOverlay))
        Button(onClick = { addSource(true) }, enabled = !isChecking) { Text(stringResource(R.string.addOverlaySource)) }
        if (isChecking) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally).padding(10.dp))
        }
    }

    addError?.let { error ->
        AlertDialog(
            onDismissRequest = { addError = null },
            title = { Text(stringResource(R.string.sourceNotAdded)) },
            text = { Text(stringResource(error)) },
            confirmButton = { TextButton(onClick = { addError = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun SourceRow(source: TileSource, removable: Boolean, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(source.displayName, modifier = Modifier.weight(1f))
        if (removable) {
            IconButton(onClick = onRemove) { Icon(AppIcons.delete, stringResource(R.string.delete), tint = Color.Red) }
        }
    }
}

@Composable
private fun NewSourceFields(url: String, onUrl: (String) -> Unit, name: String, onName: (String) -> Unit, namePlaceholder: String) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = url, onValueChange = onUrl,
                label = { Text(stringResource(R.string.url)) },
                placeholder = { Text("https://") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri,
                    capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                modifier = Modifier.weight(1f),
            )
            Text(TILE_PATH_TEMPLATE, modifier = Modifier.padding(start = 4.dp))
        }
        OutlinedTextField(
            value = name, onValueChange = onName,
            label = { Text(stringResource(R.string.name)) },
            placeholder = { Text(namePlaceholder) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
