# AGENTS.md

Guidance for AI coding agents working in this repository.

## What this is

A YIFY / YTS movie browser, rewritten from the old Ionic/Angular app (https://github.com/ravi7mech/yify_app) as two native apps that share the same features and look:

| Folder         | Platform | Stack |
|----------------|----------|-------|
| `android_app/` | Android  | Kotlin, Jetpack Compose, Material 3, Navigation (type-safe), Paging 3, Retrofit + kotlinx-serialization, OkHttp, Room, DataStore, Coil 3 |
| `ios_app/`     | iOS 17+  | Swift 5, SwiftUI, Observation (`@Observable`), `URLSession`, `AsyncImage`, no third-party dependencies |

`dev.sh` at the root builds, installs and launches either or both apps in debug mode.

## Running

```bash
./dev.sh              # both apps (Android emulator/device + iOS simulator)
./dev.sh android      # Android only
./dev.sh ios          # iOS only
./dev.sh all --logs   # then stream logcat + simulator logs
```

Overrides: `ANDROID_SERIAL`, `ANDROID_AVD`, `IOS_SIMULATOR` (name or UDID).

Manual builds:

```bash
cd android_app && ./gradlew :app:installDebug      # or :app:assembleRelease (R8-minified)
cd ios_app && xcodebuild -project YIFY.xcodeproj -scheme YIFY -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 16 Pro' -derivedDataPath build build
```

There are no automated tests yet. Verify changes by building both apps and checking them on the emulator and simulator.

## Feature parity

Both apps have these screens and must stay in sync. If you change behaviour in one app, make the same change in the other.

- **Discover**: "YIFY Browser" top bar with a search button (transparent over the hero, solid once scrolled), auto-advancing hero carousel, genre chips, shelves (Latest, Top rated, 4K, Most downloaded, genres, Fan favourites) with "See all" paged grids, pull to refresh.
- **Search**: debounced (400 ms) search, recent searches (10 max), filter chips (quality, genre, minimum rating, sort, order), "Browse by genre".
- **Details**: backdrop header with the gradient scrim, IMDb rating and optional Rotten Tomatoes rating, Download / Trailer / Save actions, stats, storyline, screenshots viewer, cast (opens IMDb), subtitles / IMDb / reviews / YTS links, suggestions.
- **Torrent sheet**: versions sorted by quality, seed health, magnet link (copied to the clipboard if no torrent app is installed), .torrent download, copy and share.
- **Saved**: bookmarked movies, available offline (Room on Android, a JSON file in Application Support on iOS).
- **Settings**: theme (System/Light/Dark), dynamic colour (Android only), clear search history, clear image cache, current API mirror, version, source link.

## Source map

| Concern | Android (`android_app/app/src/main/java/com/ravi7mech/yify/`) | iOS (`ios_app/YIFY/`) |
|---|---|---|
| API models | `data/remote/Models.kt` | `Data/Models.swift` |
| API client + mirror failover | `data/remote/YtsApi.kt`, `MirrorInterceptor.kt`, `data/MovieRepository.kt` | `Data/YtsAPI.swift` |
| Query / filters / catalog | `data/MovieQuery.kt` | `Data/MovieQuery.swift` |
| Paging | `MovieRepository.pager` (Paging 3) | `Data/MoviePager.swift` |
| Saved + settings | `data/local/`, `data/SettingsRepository.kt` | `Data/Stores.swift` |
| Magnet / external links | `util/Actions.kt` | `Data/Links.swift` |
| Header gradient + colours | `ui/components/HeaderGradient.kt`, `ui/theme/Theme.kt` | `Views/Components/Theme.swift` |
| Screens | `ui/home`, `ui/search`, `ui/browse`, `ui/details`, `ui/saved`, `ui/settings` | `Views/*.swift` |

## API notes (YTS v2)

- Docs: https://yts.pw/api. Mirrors are tried in order: `movies-api.accel.li`, `yts.pw`, `yts.gg`. The last mirror that worked is remembered. A response counts as failed if it isn't JSON or has a non-2xx status.
- Endpoints used: `list_movies.json`, `movie_details.json` (`with_images`, `with_cast`), `movie_suggestions.json`.
- `with_rt_ratings=true` is sent, but the API currently returns no RT fields. `rt_rating` / `rt_critics_rating` and showing the score as ×10% are assumptions. The RT row is hidden unless `rt_rating > 0`.
- Quality filter values: `480p`, `720p`, `1080p`, `1080p.x265`, `2160p`, `3D`. Display them as "1080p x265" with `qualityLabel`.
- Paged lists sorted by date can shift between requests, so both apps remove duplicate movies by id.
- Every field can be missing. Android uses defaults on its `@Serializable` classes; iOS uses custom `init(from:)` with `decodeIfPresent ?? default`. Keep it that way.

## Conventions

- Bundle/application id: `com.ravi7mech.yify`. Version `2.0.0`. Android minSdk 26 / target 35; iOS deployment target 17.0.
- The iOS project uses Xcode 16 **synchronized folders**: any file added under `ios_app/YIFY/` is compiled automatically, with no `project.pbxproj` edits needed. Don't add a project generator.
- iOS uses Swift 5 language mode; `@MainActor @Observable` classes hold UI state.
- Header gradient colours: violet `#6A11CB` → magenta `#D62F8C` → orange `#FF8A00`, with a dark band at the top and a fade into the background at the bottom.
- Brand green `#6AC045`, IMDb yellow `#F5C518`, RT red `#F73815`.
- App icon: generated for both platforms by `swift design/generate_icons.swift` (Android adaptive-icon vectors + iOS light/dark/tinted PNGs). Edit the script, not the generated files.
- Keep code comments rare; only explain non-obvious behaviour.
- Don't commit build output: `android_app/build`, `android_app/app/build`, `ios_app/build`.
- The Android release build is signed with the debug key. Configure a real keystore before publishing.
