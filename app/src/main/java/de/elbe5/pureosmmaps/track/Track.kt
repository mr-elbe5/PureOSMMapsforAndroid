/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.track

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.Xml
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.elbe5.pureosmmaps.PureOSMMapsApp
import de.elbe5.pureosmmaps.R
import de.elbe5.pureosmmaps.data.BasePaths
import de.elbe5.pureosmmaps.data.Coordinate
import de.elbe5.pureosmmaps.data.Formats
import de.elbe5.pureosmmaps.data.fileNameSafe
import de.elbe5.pureosmmaps.data.xmlEscaped
import de.elbe5.pureosmmaps.map.CoordinateRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * A recorded or imported track with its statistics and a preview image
 * (map tiles with the track drawn on top).
 */
class Track(
    val id: String = UUID.randomUUID().toString(),
    val creationDate: Long = System.currentTimeMillis(),
    name: String = "Tour",
) {
    var name by mutableStateOf(name)
    var trackpoints: MutableList<Trackpoint> = mutableListOf()
        private set
    var distance = 0.0
        private set
    var upDistance = 0.0
        private set
    var downDistance = 0.0
        private set
    var coordinateRegion: CoordinateRegion? = null
        private set
    var centerCoordinate: Coordinate? = null
        private set

    /** Whether the preview file exists. */
    var previewExists by mutableStateOf(false)
        private set
    /** Incremented whenever the preview file changes, so views reload it. */
    var previewVersion by mutableIntStateOf(0)
        private set

    val startTime get() = trackpoints.firstOrNull()?.timestamp ?: System.currentTimeMillis()
    val endTime get() = trackpoints.lastOrNull()?.timestamp ?: System.currentTimeMillis()
    /** The duration in seconds. */
    val duration get() = (endTime - startTime) / 1000
    val durationString get() = Formats.durationString(duration)

    val previewFile get() = File(BasePaths.previewDir, "track_v2_$id.jpg")

    fun setNameByDate() {
        name = PureOSMMapsApp.str(R.string.tourOf, Formats.dateTimeString(startTime))
    }

    /** Takes over recorded trackpoints and names the track by date. */
    fun setTrackpoints(points: List<Trackpoint>) {
        if (points.isNotEmpty()) {
            trackpoints = points.toMutableList()
            updateFromTrackpoints()
            setNameByDate()
        }
    }

    /** Recomputes distance, climb, descent and the region from the trackpoints. */
    fun updateFromTrackpoints() {
        if (trackpoints.isEmpty()) return
        distance = 0.0
        upDistance = 0.0
        downDistance = 0.0
        var last: Trackpoint? = null
        for (tp in trackpoints) {
            if (last != null) {
                distance += last.coordinate.distanceTo(tp.coordinate)
                val tpAlt = tp.altitude
                val lastAlt = last.altitude
                if (tpAlt != null && lastAlt != null) {
                    val verticalDiff = tpAlt - lastAlt
                    if (verticalDiff > 0) upDistance += verticalDiff else downDistance -= verticalDiff
                }
            }
            last = tp
        }
        updateCoordinateRegion()
    }

    /**
     * Removes the trackpoints before (or after) [index]. The point at the
     * index stays, and at least two points must remain.
     *
     * @return whether points were removed.
     */
    fun cutTrackpoints(index: Int, before: Boolean): Boolean {
        if (index !in trackpoints.indices) return false
        val remaining = if (before) trackpoints.size - index else index + 1
        if (remaining < 2 || remaining >= trackpoints.size) return false
        trackpoints = if (before) trackpoints.subList(index, trackpoints.size).toMutableList()
        else trackpoints.subList(0, index + 1).toMutableList()
        updateFromTrackpoints()
        return true
    }

    fun updateCoordinateRegion() {
        val region = trackpoints.coordinateRegion
        coordinateRegion = region
        centerCoordinate = region.center
    }

    // GPX

    fun gpxString(): String {
        val sb = StringBuilder()
        sb.append("<?xml version='1.0' encoding='UTF-8'?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"Pure OSM Maps\" xmlns=\"http://www.topografix.com/GPX/1/1\" " +
                "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" " +
                "xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd\">\n")
        sb.append("<metadata><name>${name.xmlEscaped}</name></metadata>\n")
        sb.append("<trk><name>${name.xmlEscaped}</name><trkseg>\n")
        for (tp in trackpoints) sb.append(tp.gpxString)
        sb.append("</trkseg></trk>\n</gpx>\n")
        return sb.toString()
    }

    /** Writes the track as GPX file to the export directory. */
    fun createGPXFile(): File? {
        val file = File(BasePaths.exportDir, "track_${name.fileNameSafe}_${Formats.fileNameString(startTime)}.gpx")
        return try {
            file.parentFile?.mkdirs()
            file.writeText(gpxString())
            file
        } catch (e: Exception) {
            Log.w("Track", "could not write gpx file: ${e.message}")
            null
        }
    }

    // preview

    /** Creates the preview image in the background if it does not exist yet. */
    fun assertPreview() {
        if (previewFile.exists()) {
            previewExists = true
            return
        }
        File(BasePaths.previewDir, "track_$id.jpg").delete()
        PureOSMMapsApp.scope.launch {
            if (TrackImageCreator.createImage(this@Track)) {
                previewExists = true
                previewVersion++
            }
        }
    }

    suspend fun recreatePreview() {
        previewExists = false
        withContext(Dispatchers.IO) { previewFile.delete() }
        if (TrackImageCreator.createImage(this)) {
            previewExists = true
            previewVersion++
        }
    }

    suspend fun loadPreview(): Bitmap? = withContext(Dispatchers.IO) {
        if (previewFile.exists()) BitmapFactory.decodeFile(previewFile.path) else null
    }

    fun prepareToDelete() {
        previewFile.delete()
    }

    // persistence

    fun toJson() = JSONObject().apply {
        put("id", id)
        put("creationDate", creationDate)
        put("name", name)
        put("trackpoints", JSONArray().apply { trackpoints.forEach { put(it.toJson()) } })
        put("distance", distance)
        put("upDistance", upDistance)
        put("downDistance", downDistance)
        coordinateRegion?.let { put("coordinateRegion", it.toJson()) }
    }

    companion object {

        fun fromJson(json: JSONObject): Track {
            val track = Track(
                json.optString("id").ifEmpty { UUID.randomUUID().toString() },
                json.optLong("creationDate", System.currentTimeMillis()),
                json.optString("name"))
            json.optJSONArray("trackpoints")?.let { array ->
                for (i in 0 until array.length()) {
                    track.trackpoints.add(Trackpoint.fromJson(array.getJSONObject(i)))
                }
            }
            track.distance = json.optDouble("distance", 0.0)
            track.upDistance = json.optDouble("upDistance", 0.0)
            track.downDistance = json.optDouble("downDistance", 0.0)
            track.updateCoordinateRegion()
            track.previewExists = track.previewFile.exists()
            return track
        }

        /**
         * Reads a GPX file. The track gets the first name in the file, or a
         * name made from its start time.
         *
         * @return the track, or `null` if the file has no trackpoints.
         */
        fun loadFromGpx(input: InputStream): Track? {
            val track = Track()
            var gpxName: String? = null
            var currentPoint: Trackpoint? = null
            var currentTag: String? = null
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.substringAfter(':')
                        if (currentTag == "trkpt") {
                            val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                            val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                            currentPoint = if (lat != null && lon != null) Trackpoint(lat, lon) else null
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                // names of single trackpoints are ignored
                                "name" -> if (currentPoint == null && gpxName == null) gpxName = text
                                "time" -> currentPoint?.timestamp = Formats.parseIsoDate(text)
                                "ele" -> currentPoint?.altitude = text.toDoubleOrNull()
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.substringAfter(':') == "trkpt") {
                            currentPoint?.let { track.trackpoints.add(it) }
                            currentPoint = null
                        }
                        currentTag = null
                    }
                }
                event = parser.next()
            }
            if (track.trackpoints.isEmpty()) return null
            track.updateFromTrackpoints()
            if (gpxName != null) track.name = gpxName else track.setNameByDate()
            return track
        }
    }
}
