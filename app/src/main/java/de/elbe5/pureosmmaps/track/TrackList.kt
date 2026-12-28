/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import de.elbe5.pureosmmaps.data.StatusManager
import org.json.JSONArray
import org.json.JSONObject

/** All saved tracks, stored with [StatusManager] under [STORE_KEY]. */
object TrackList {

    private const val STORE_KEY = "tracks"

    val tracks = mutableStateListOf<Track>()

    fun load() {
        tracks.clear()
        val array = StatusManager.getJson(STORE_KEY)?.optJSONArray("tracks") ?: return
        for (i in 0 until array.length()) {
            try {
                tracks.add(Track.fromJson(array.getJSONObject(i)))
            } catch (e: Exception) {
                Log.w("TrackList", "could not read track: ${e.message}")
            }
        }
        Log.d("TrackList", "got ${tracks.size} local tracks")
    }

    fun save() {
        val json = JSONObject()
        json.put("tracks", JSONArray().apply { tracks.forEach { put(it.toJson()) } })
        if (StatusManager.saveJson(STORE_KEY, json)) {
            Log.d("TrackList", "saved ${tracks.size} local tracks")
        }
    }

    fun addTrack(track: Track) {
        tracks.add(track)
        save()
    }

    /** Removes a track and its preview, and saves the list. */
    fun deleteTrack(track: Track) {
        track.prepareToDelete()
        tracks.remove(track)
        if (VisibleTrack.trackpoints.isNotEmpty() && VisibleTrack.trackpoints.first() === track.trackpoints.firstOrNull()) {
            VisibleTrack.reset()
        }
        save()
    }
}
