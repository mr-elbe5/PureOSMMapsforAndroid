/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.data

import androidx.compose.runtime.mutableStateListOf
import de.elbe5.pureosmmaps.track.Track

/** The screens that can be opened on top of the map. */
sealed interface NavigationDestination {
    data object Settings : NavigationDestination
    data object MapSettings : NavigationDestination
    data object TrackList : NavigationDestination
    data class EditTrack(val track: Track) : NavigationDestination
    data object EditMapSources : NavigationDestination
    data object Search : NavigationDestination
    data object Help : NavigationDestination
}

/** The navigation stack. Empty means the map is shown. */
object NavigationModel {

    val path = mutableStateListOf<NavigationDestination>()

    val current: NavigationDestination? get() = path.lastOrNull()

    fun push(destination: NavigationDestination) {
        path.add(destination)
    }

    fun pop() {
        if (path.isNotEmpty()) path.removeAt(path.lastIndex)
    }

    fun popToRoot() {
        path.clear()
    }
}
