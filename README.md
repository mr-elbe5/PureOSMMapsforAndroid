# Pure OSM Maps for Android

The Android version of Pure OSM Maps, ported from the iOS app to Kotlin and Jetpack Compose. It shows OpenStreetMap-based maps and records and manages GPS tracks.

## Features

- **Maps**: Raster tile maps from selectable sources. OpenStreetMap, Elbe5 Topo and OpenTopoMap are built in, and you can add your own tile server URLs.
- **Overlays**: Extra tile layers over the map, e.g. hiking trails from Waymarked Trails or Elbe5.
- **Offline use**: Tiles are cached on the device. Tiles of the visible area can be preloaded up to zoom level 16. Preloading is not available for the OpenStreetMap tile servers, because their [tile usage policy](https://operations.osmfoundation.org/policies/tiles/) forbids bulk downloading.
- **Location**: The current position, direction and altitude. The map can follow your location.
- **Search**: Places via [Nominatim](https://nominatim.org/), and the address and altitude of the map center.
- **Tracks**: Record tracks (also in the background), import and export GPX files, list tracks with statistics and a preview, rename a track, cut off its start or end, and delete it.
- **Routes**: A route is a track to follow, drawn in orange below the track being recorded (yellow). Set a saved track as route, or import a GPX file as route. The route's distance, climb and descent are shown; it can be hidden, shown again or unloaded, and is kept across app restarts.
- **Languages**: English and German.

## Requirements

- Android Studio with the Android SDK 37
- A device or emulator with Android 7.0 (API 24) or later

The app uses the platform location API, so it does not need Google Play Services.

## Building

Open the project in Android Studio and run the `app` configuration, or build from the command line:

    ./gradlew :app:assembleDebug

## Project Structure

All code is in `app/src/main/java/de/elbe5/pureosmmaps`:

| Package | Content |
|---|---|
| `data` | Settings, storage (`StatusManager`), paths, navigation, HTTP, coordinates and formatting |
| `map` | Web Mercator math (`World`), tile sources, the viewport and tile logic (`MapStatus`), tile loading and caching, preloading |
| `location` | Location and heading updates (`LocationService`) and the current location (`LocationStatus`) |
| `track` | Tracks, the route, GPX import/export, recording, preview images, and the foreground service used while recording |
| `search` | Nominatim search and reverse geocoding |
| `ui` | The Compose screens: the map screen and the search, track, settings, map settings and help screens |

The strings are in `res/values/strings.xml` (English) and `res/values-de/strings.xml` (German). Help texts have the prefix `help_`.

## Differences from the iOS App

- There is no Wear OS counterpart of the Apple Watch app.
- Recording in the background uses a foreground service with a notification instead of the *Always* location permission.
- Tracks are exported with the Android share sheet instead of a folder picker.

## Permissions

- **Location**: Shows the current position and records tracks.
- **Foreground service (location)**: Keeps recording while the app is in the background.
- **Notifications**: Shows the notification while a track is recorded (Android 13+).
- **Internet**: Loads map tiles, search results and elevations.

## Map Data and Attribution

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors. Each tile source has its own terms of use and attribution requirements. Check them before adding a source.

## Author

Michael Rönnau, [elbe5.de](https://www.elbe5.de)
