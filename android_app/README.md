# YIFY Movies (Android)

Native Kotlin rewrite of the original Ionic/Angular [yify_app](https://github.com/ravi7mech/yify_app).

## Stack

Jetpack Compose · Material 3 (dynamic colour) · Navigation (type-safe) · Paging 3 · Retrofit + kotlinx-serialization · OkHttp · Room · DataStore · Coil 3

## Features

- Discover: hero carousel, Latest / Top Rated / genre rows, "See all" paged grids
- Search with history and advanced filters (quality, genre, rating, sort, order)
- Movie details with shared-element transitions, trailer, cast, screenshots, IMDb/YTS links, subtitles
- Torrent sheet: magnet links (copied to the clipboard if no torrent app is installed) and .torrent downloads
- Saved movies (offline, Room)
- Settings: System/Light/Dark theme, dynamic colour, clear history and image cache
- Automatic failover between YTS API mirrors

## Build & run

```bash
./gradlew installDebug        # install on a connected device or emulator
./gradlew assembleRelease     # minified APK in app/build/outputs/apk/release
```

Or run `../dev.sh android` from here, or open this folder in Android Studio. Requires JDK 17+ and minSdk 26.

> The release build is signed with the debug key. Configure a real keystore before publishing.
