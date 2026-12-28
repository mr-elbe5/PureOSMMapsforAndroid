/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.data

import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * Saves and loads app state as JSON files in [BasePaths.statusDir], one file
 * per key.
 */
object StatusManager {

    private fun file(key: String) = File(BasePaths.statusDir, "$key.json")

    fun getJson(key: String): JSONObject? {
        val file = file(key)
        if (!file.exists()) return null
        return try {
            JSONObject(file.readText())
        } catch (e: Exception) {
            Log.w("StatusManager", "could not read $key: ${e.message}")
            null
        }
    }

    fun saveJson(key: String, json: JSONObject): Boolean {
        return try {
            val file = file(key)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.toString())
            // replace in one step, so a partly written file is never read
            tmp.renameTo(file)
        } catch (e: Exception) {
            Log.w("StatusManager", "could not save $key: ${e.message}")
            false
        }
    }
}
