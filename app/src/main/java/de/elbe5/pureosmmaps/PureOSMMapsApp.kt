/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps

import android.app.Application
import android.content.Context
import androidx.annotation.StringRes
import de.elbe5.pureosmmaps.data.BasePaths
import de.elbe5.pureosmmaps.data.Settings
import de.elbe5.pureosmmaps.map.MapDefaults
import de.elbe5.pureosmmaps.map.MapSources
import de.elbe5.pureosmmaps.map.MapStatus
import de.elbe5.pureosmmaps.search.SearchStatus
import de.elbe5.pureosmmaps.track.Route
import de.elbe5.pureosmmaps.track.TrackList
import kotlinx.coroutines.MainScope

/**
 * The application. At creation it sets up the directories and loads all
 * saved state (corresponds to `MobileApp` on iOS).
 */
class PureOSMMapsApp : Application() {

    companion object {
        lateinit var instance: PureOSMMapsApp
            private set

        /** The application context, for code outside of activities and views. */
        val context: Context get() = instance.applicationContext

        /** Scope for work that belongs to the app rather than to a single screen. */
        val scope = MainScope()

        /** Returns a localized string outside of composables. */
        fun str(@StringRes id: Int, vararg args: Any): String =
            if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        BasePaths.initializeDirs(this)
        MapDefaults.startZoom = 14
        MapSources.load()
        Settings.load()
        MapStatus.load()
        TrackList.load()
        Route.load()
        SearchStatus.load()
        BasePaths.deleteTemporaryFiles()
    }

    /** Saves all state, e.g. when the app goes to the background. */
    fun saveAll() {
        MapSources.save()
        Settings.save()
        MapStatus.save()
        TrackList.save()
        SearchStatus.save()
    }
}
