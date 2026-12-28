/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.data

import android.content.Context
import android.util.Log
import java.io.File

/**
 * The app directories.
 *
 * - `tiles`: the tile cache, one subdirectory per tile source (app files).
 * - `status`: saved state as JSON files (app files).
 * - `previews`: track preview images (cache, can be recreated).
 * - `export`: temporary GPX files for sharing (cache).
 */
object BasePaths {

    lateinit var tileDir: File
        private set
    lateinit var statusDir: File
        private set
    lateinit var previewDir: File
        private set
    lateinit var exportDir: File
        private set

    fun initializeDirs(context: Context) {
        tileDir = File(context.filesDir, "tiles")
        statusDir = File(context.filesDir, "status")
        previewDir = File(context.cacheDir, "previews")
        exportDir = File(context.cacheDir, "export")
        for (dir in listOf(tileDir, statusDir, previewDir, exportDir)) {
            if (!dir.exists() && !dir.mkdirs()) {
                Log.w("BasePaths", "directory could not be created: ${dir.path}")
            }
        }
        Log.d("BasePaths", "tile dir is: ${tileDir.path}")
    }

    /** Deletes temporary files, e.g. exported GPX files. */
    fun deleteTemporaryFiles() {
        val count = deleteAllFiles(exportDir)
        if (count > 0) Log.d("BasePaths", "$count temporary file(s) deleted")
    }

    /** Deletes all files in a directory, but not the directory itself. */
    fun deleteAllFiles(dir: File): Int {
        var count = 0
        dir.listFiles()?.forEach {
            if (it.deleteRecursively()) count++
        }
        return count
    }
}
