/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Man
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.elbe5.pureosmmaps.data.NavigationModel

/** The icons of the app, named after the SF Symbols of the iOS version. */
object AppIcons {
    val search = Icons.Filled.Search
    val tracks = Icons.AutoMirrored.Filled.DirectionsWalk
    val map = Icons.Filled.Map
    val settings = Icons.Filled.Settings
    val info = Icons.Outlined.Info
    val center = Icons.Filled.MyLocation
    val centerInfo = Icons.Filled.CenterFocusWeak
    val zoomIn = Icons.Filled.AddCircleOutline
    val zoomOut = Icons.Filled.RemoveCircleOutline
    val refresh = Icons.Filled.Refresh
    val compass = Icons.Outlined.Explore
    val altitude = Icons.Filled.Terrain
    val recording = Icons.AutoMirrored.Filled.DirectionsWalk
    val notRecording = Icons.Filled.Man
    val route = Icons.Filled.Route
    val showRoute = Icons.Filled.Visibility
    val hideRoute = Icons.Filled.VisibilityOff
    val distance = Icons.AutoMirrored.Filled.ArrowForward
    val upHill = Icons.Filled.ArrowUpward
    val downHill = Icons.Filled.ArrowDownward
    val import = Icons.Filled.FileDownload
    val export = Icons.Filled.Share
    val edit = Icons.Filled.Edit
    val delete = Icons.Filled.Delete
    val back = Icons.AutoMirrored.Filled.ArrowBack
}

/** The light gray of the iOS system background, used behind the map. */
val MapBackground = Color(0.949f, 0.949f, 0.97f)
val GrayMenuBackground = Color(0.949f, 0.949f, 0.97f, 0.5f)

/** A round icon button on the map (`roundButton()` on iOS). */
@Composable
fun RoundIconButton(icon: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
                    enabled: Boolean = true, tint: Color = Color.Black, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(40.dp)) {
        Icon(icon, contentDescription, tint = if (enabled) tint else tint.copy(alpha = 0.3f),
            modifier = Modifier.size(28.dp))
    }
}

/** A half transparent rounded background for button groups (`grayMenu()` on iOS). */
fun Modifier.grayMenu() = this.background(GrayMenuBackground, RoundedCornerShape(10.dp))

/** A sub screen with a title bar and a back button, and scrolling content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(title: String, actions: @Composable RowScope.() -> Unit = {},
              scrollable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { NavigationModel.pop() }) {
                        Icon(AppIcons.back, contentDescription = null)
                    }
                },
                actions = actions,
            )
        }
    ) { padding ->
        val base = Modifier.fillMaxSize().padding(padding)
        Column(
            modifier = if (scrollable) base.verticalScroll(rememberScrollState()).padding(20.dp)
            else base,
            content = content,
        )
    }
}

/** A checkbox with its label (the iOS toggle style of the app). */
@Composable
fun CheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label)
    }
}

/** A segmented picker (the iOS picker style of the app). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SegmentedPicker(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
            ) {
                Text(label(option), maxLines = 1, fontSize = 13.sp)
            }
        }
    }
}

/** A small explanatory text (`hint()` on iOS). */
@Composable
fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
fun Header(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(vertical = 8.dp))
}

/** A row with a label on the left and a value on the right. */
@Composable
fun ValueRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value)
    }
}
