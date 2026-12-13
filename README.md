# YIFY Movies

Native rewrite of the original Ionic/Angular [yify_app](https://github.com/ravi7mech/yify_app) as two apps:

- [`android_app/`](android_app/README.md): Kotlin + Jetpack Compose, including an in-app torrent streaming player with subtitles (prototype)
- [`ios_app/`](ios_app/README.md): Swift + SwiftUI

```bash
./dev.sh            # run both apps in dev mode
./dev.sh android    # Android emulator/device only
./dev.sh ios        # iOS simulator only
./dev.sh --logs     # also stream app logs
```

See [AGENTS.md](AGENTS.md) for architecture, conventions and API notes.

## Screenshots

Full-resolution screenshots and a short screen recording (`tour.mp4`) of each app are in [`media/android/`](media/android) and [`media/ios/`](media/ios).

| | Discover | Details | Download | Search | Saved |
|---|---|---|---|---|---|
| Android | <img src="media/android/01-discover.png" width="150"> | <img src="media/android/03-details.png" width="150"> | <img src="media/android/04-download-sheet.png" width="150"> | <img src="media/android/07-search-results.png" width="150"> | <img src="media/android/09-saved.png" width="150"> |
| iOS | <img src="media/ios/01-discover.png" width="150"> | <img src="media/ios/03-details.png" width="150"> | <img src="media/ios/04-download-sheet.png" width="150"> | <img src="media/ios/07-search-results.png" width="150"> | <img src="media/ios/08-saved.png" width="150"> |
