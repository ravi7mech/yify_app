# YIFY Movies (iOS)

Native SwiftUI version of the YIFY browser. It has the same features and look as the Android app in `../android_app`.

## Stack

SwiftUI · Observation · NavigationStack · URLSession (with automatic switching between YTS API servers) · AsyncImage + URLCache. No third-party dependencies.

## Build & run

```bash
../dev.sh ios                 # build, install and launch on a simulator
open YIFY.xcodeproj           # or run it from Xcode
```

Requires Xcode 16+ and iOS 17+. The project uses synchronized folders, so new files under `YIFY/` are picked up automatically.
