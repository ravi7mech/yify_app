# YIFY Movies (Android)

Native Kotlin rewrite of the original Ionic/Angular [yify_app](https://github.com/ravi7mech/yify_app).

## Stack

Jetpack Compose · Material 3 (dynamic colour) · Navigation (type-safe) · Paging 3 · Retrofit + kotlinx-serialization · OkHttp · Room · DataStore · Coil 3 · Media3 ExoPlayer · libtorrent4j

## Features

- Discover: hero carousel, Latest / Top Rated / genre rows, "See all" paged grids
- Search with history and advanced filters (quality, genre, rating, sort, order)
- Movie details with shared-element transitions, trailer, cast, screenshots, IMDb/YTS links, subtitles
- Torrent sheet: **Stream now** (play while downloading) and **Stream later** (download the whole movie in the background to watch anytime, even offline), magnet links (copied to the clipboard if no torrent app is installed) and .torrent downloads
- Torrent streaming (prototype): plays a torrent while it downloads, in a full-screen landscape player with seeking and live peer/speed stats. Settings → "Stream a magnet link" plays any magnet
- Subtitles in the player: `.srt`/`.vtt`/`.ass` files inside the torrent, YIFY Subtitles (matched by IMDb id), or a file from the device; S/M/L size
- Saved movies (offline, Room)
- Player picture size: Fit (letterbox), Crop (fill and crop edges) or Stretch (fill and distort); the choice is remembered
- Streams tab: All / Downloads filter, Download over Wi-Fi only switch, live background-download status, Download for offline / Stop download, and every streamed torrent with watch position, time left, download progress and space used, plus "time watched" and "on device" totals. Tap to resume from the saved point (with the same subtitle), "Play from start", or Remove to free the space
- Settings: System/Light/Dark theme, dynamic colour, clear history and image cache
- Automatic failover between YTS API mirrors

## Build & run

```bash
./gradlew installDebug        # install on a connected device or emulator
./gradlew assembleRelease     # minified APK in app/build/outputs/apk/release
```

Or run `../dev.sh android` from here, or open this folder in Android Studio. Requires JDK 17+ and minSdk 26.

> The release build is signed with the debug key. Configure a real keystore before publishing.

## How streaming works

`stream/TorrentEngine.kt` runs a libtorrent session only while something is playing. It resolves the magnet, then downloads only the largest video file plus any subtitle files. `TorrentDataSource` is a Media3 `DataSource` that reads the video straight from the download folder. Each read sets piece deadlines for about the next 24 MB and blocks until the piece it needs arrives, so seeking jumps the download to the new position. Downloaded data is kept in `files/streams/<info-hash>/`. When the player closes, libtorrent's resume data (including the torrent metadata) is saved next to it. Resuming therefore starts instantly, with no peer lookup and no re-checking of data already on disk, and a fully downloaded stream plays offline. The library (`stream/StreamLibrary.kt`, Room table `streams`) saves position, duration, downloaded bytes, watched time and the chosen subtitle every 5 s and whenever playback pauses. Data on disk with no matching library entry (failed or cancelled opens) is cleaned up at app start.

**Stream later** queues the stream (`offline = 1`) and starts `stream/DownloadService`, a `dataSync` foreground service. It downloads queued streams one at a time, shows progress with a Cancel action in a notification, posts "ready" when done, and stops when the queue is empty. Interrupted downloads (app killed, reboot, Android 15's 6 h/day `dataSync` limit) resume the next time the app opens. The player and the service can use the same torrent at once; `TorrentEngine` shares and ref-counts it.

**Download over Wi-Fi only** (a switch on the Streams tab, on by default) restricts Stream later downloads to unmetered networks. On mobile data the service pauses the current download (keeping what's downloaded), shows "Waiting for Wi-Fi" without holding a wake lock, and resumes on its own when Wi-Fi returns or the switch is turned off. Stream now is never restricted.

Limitations: playback only continues while the player is open. Downloaded data stays until you remove the stream. While streaming, the app uploads pieces to other peers and your IP is visible to them, like any BitTorrent client. Only stream content you have the rights to. The native libraries make the APK about 21 MB.

## Android TV (e.g. OnePlus TV)

`YIFY-Browser-TV-2.0.0.apk` (`./gradlew :app:assembleTv`, about 15 MB, ARM only) is the TV build. The phone APK also switches to TV mode when it is installed on an Android TV.

Installing it on a TV (sideloading, since it isn't on the Play Store):
1. On the TV, go to Settings → Device Preferences → Security & restrictions, and allow **Unknown sources** for the app you'll install with (for example a file manager).
2. Copy the APK to a USB stick, or send it with an app like "Send Files to TV", then open it in the file manager and install.
3. The app appears in the TV's app row with its banner.

### Installing over Wi‑Fi with adb (no USB stick or file manager)

Works from a Mac on the same Wi‑Fi as the TV (tested on a OnePlus TV, model C00, Android TV 10).

1. **Enable debugging on the TV (one time):** Settings → Device Preferences → About → select **Build** 7 times. Then in Device Preferences → **Developer options**, turn on **USB debugging** (and **Network debugging** / **ADB over network** if it's listed).
2. **Find the TV's IP:** Settings → Network & Internet → your Wi‑Fi network, or Device Preferences → About → Status. If you can't find it, scan the network from the Mac. The TV is the device with Chromecast/Android TV ports (8008, 8009, 6466) open:
   ```bash
   for i in $(seq 1 254); do ping -c1 -W300 192.168.1.$i >/dev/null 2>&1 & done; wait
   for ip in $(arp -a | grep -o '192\.168\.1\.[0-9]*' | sort -u); do nc -z -G1 $ip 8009 2>/dev/null && echo "TV? $ip"; done
   ```
3. **Connect and install:**
   ```bash
   adb connect <tv-ip>:5555          # accept "Allow USB debugging?" on the TV (tick Always allow)
   adb install -r android_app/YIFY-Browser-TV-2.0.0.apk
   adb disconnect <tv-ip>:5555
   ```
   Use `install -r` for updates too. It keeps Continue watching and My list.

Troubleshooting:
- **`failed to connect … No route to host`** even though `nc -z <tv-ip> 5555` succeeds: macOS's Local Network privacy setting is blocking the adb server. Run `adb kill-server && adb start-server` from your terminal, then connect again.
- **`unauthorized`**: accept the prompt on the TV and run `adb devices` again.
- **Connection refused**: debugging is off on the TV, or the TV's IP changed (for example after a router restart).
- When you're done, you can turn off USB debugging on the TV so that other devices on your network can't connect to it with adb.

What's different in TV mode:
- A separate remote-first interface (`ui/tv/`) modelled on a tvOS-style design. It has a top menu (Search, For you, Categories, Yours, Settings). "For you" shows the featured movie full-screen behind everything (Left/Right switch movies), with shelves below. The movie page is full-screen too, with Watch now / + / Trailer, then "You might also like"; coming back up to Watch now scrolls the page back to the top. Search has the phone's filters (genre, quality, IMDb rating, sort, order, reset); Down from the search box reaches them. The focused item gets a white outline and grows slightly, and focus returns to where you were when you go back.
- It reuses the phone app's services: repositories, ViewModels, the torrent engine, the stream library and the player.
- **No downloads**: Stream later, magnet/.torrent links and sharing are hidden.
- **Low storage**: each stream keeps only a window of up to 300 MB on disk (free space minus a 120 MB reserve, at least 40 MB). Pieces that fall behind playback are freed by punching holes in the file (`cpp/sparse.c`), and nothing is uploaded to other peers. Seeking back re-downloads what was freed. When the player closes the data is deleted; only a few KB of torrent metadata are kept, so the movie reopens quickly and Continue watching remembers the position.
- **Low memory**: smaller video buffer (24 MB), image cache capped at 24 MB on disk and 10 % of RAM, fewer peer connections, plain file I/O instead of memory-mapping. In testing the app used about 70 MB of RAM on the emulator and about 105 MB on a real OnePlus TV (home screen).
- Remote control in the player:
  - Controls hidden: Left/Right seek 10 s straight away, any other D-pad key shows the controls.
  - Centre row (−10 / play-pause / +10): Left/Right move between the buttons, OK presses them, Up moves to the top bar (picture size, subtitles: Left/Right between them, Down/Back returns), Down moves to the seek bar.
  - Seek bar (turns green when focused): Left/Right jump through the movie, 10 s at a time, then 30 s and 1 min while held. A "+12:30 · 47:10 / 1:33:56" preview shows the target, and the jump happens when you let go (or press OK). On low-storage TVs the download window then moves to the new position.
  - The remote's ⏪ / ⏩ media keys seek 10 s at any time.
- Movie titles on "For you" and the movie page look like the poster: the film's own title logo from TMDB when you add a free TMDB API key (Settings → Movie title logos; themoviedb.org → Settings → API), otherwise a poster-style font (Bebas Neue, SIL Open Font License, bundled in `res/font`). Typing a long key with the remote is slow; from a computer you can use `adb shell input text <key>` while the key field is open. Some TVs cut long input short (the OnePlus TV stopped at about 200 characters), so type a long read-access token in two parts and check the field before saving.
- The featured movie on "For you" moves on by itself every 8 s (it pauses while it's focused). The home screen and movie pages load a sharp still from the movie over YTS's blurred backdrop.
