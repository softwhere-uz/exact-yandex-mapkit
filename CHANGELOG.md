# Changelog

All notable changes to this package are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the package uses
[Semantic Versioning](https://semver.org/).

## [0.4.1] - 2026-12-05

### Verified (2026-12-06, the first npm release)

- On Exact `f7788c9e6`: an API 35 emulator with a real key ran 0.4.1 (`test android` 3 of 3; tiles, markers, a selected caption, night, the dashed route); an iPhone 12 (iOS 27.2.1) ran 0.4.0 with a real key (the Swift package 0.4.1 is not published yet, so 0.4.1 was not built for iOS); the web box passes `verify` (3 tests); `test/web.test.mjs`, `test/kotlin.sh` and `test/swift.sh` pass.
- The example now pins the Swift package 0.4.1 in `Package.resolved` (it still pinned 0.4.0), and its `gradle.lockfile` gained the `androidx.window` 1.5.0 entries this Exact resolves.

### Fixed

- The selected marker's caption no longer stops mid-word at 28 characters. A label that does not fit is cut to 27
  characters (graphemes, so an accent or an emoji is never split), back to the last space when that keeps at least
  half of it, without trailing punctuation, and ends with "…". Runs of space become one. Android and iOS share the
  rule (`PinLook.caption`), and `test/kotlin.sh` and `test/swift.sh` check it against the same table.
- The person's own position no longer covers the pins near it. MapKit's large 3D arrow (or pin) is redrawn as a
  small flat dot, 14 dp/pt of blue in a 3 dp/pt paper ring with a soft shadow (night: a lighter blue on a dark ring),
  under the markers (`zIndex` −10), with a faint accuracy circle and no outline. Android and iOS.
- The iOS half needs the Swift package `exact-yandex-mapkit-ios` 0.4.1 (revision
  `e7c985640da20383bb8c68589534a4788d320742`).

## [0.4.0] - 2026-12-05

### Added

- The pin look, on Android and iOS, opt-in per marker with three new marker fields:
  - `look: "pin"` draws the marker as a rounded lozenge (26 dp/pt tall) on a 6 dp pointer, anchored at the pointer's
    tip so the tip sits on the station's point. It holds a bolt glyph and the marker's `text`.
  - `text` is a short label inside the pin, such as the power (`"120"`), in bold 12 sp/pt with tabular figures
    (Android `fontFeatureSettings "tnum"`, iOS `monospacedDigitSystemFont`); trimmed and cut at 5 characters. Without
    it the pin is a 26 dp circle with the bolt only.
  - `accent: true` adds a 2 dp ring in the accent colour (`#2A4FE0`, night `#6F8BFF`) outside the paper outline.
  - The status sets the fill and the glyph: free is filled `#0A7F50` (night `#2FBF7F`), busy `#F2A626` (night
    `#FFB547`), offline is paper with a red border and a diagonal bar instead of the bolt, unknown is paper with a
    grey dashed border. Every text colour is 4.5:1 or better on its fill. A paper outline and a soft shadow are drawn
    into the image.
  - The selected pin is 1.2 times larger, with a stronger shadow and its `label` underneath, still anchored at its tip.
  - Selecting a pin pops it in: its icon scale springs from 0.82 to 1 in about 0.3 s (a damped spring, stiffness 439,
    damping 34), on the selected placemark only, and not when animations are off (Android's animator duration scale 0,
    iOS Reduce Motion).
  - When any marker is a pin, clusters are pin clusters: a paper disc of 32, 38, 44 or 50 dp by count, the count
    (`999+` above 999), and a ring whose arc in the free colour is the share of the cluster's markers that are free,
    rounded to twelfths so images repeat.
  - Images are shared by look, one `ImageProvider` (Android) or `UIImage` (iOS) per look, as in 0.3.1; the image
    caches hold 256 looks instead of 96.
- `test/kotlin.sh`: the pin arithmetic runs on a JVM, and every `android/*.kt` compiles against android.jar, MapKit's
  classes and the part of Exact's package seam the package uses (`test/kotlin/ExactSeam.kt`), with the Kotlin compiler
  in Gradle's cache.
- `test/swift.sh`: the same pin arithmetic (`PinLook.swift`), checked with any host Swift toolchain.
- `test/web.test.mjs` checks the pin colours' contrast.

### Changed

- The iOS map comes from the `exact-yandex-mapkit-ios` Swift package 0.4.0 (revision `716e564`), which
  `apple/exact.json` names. It is not published yet; until it is, serve it with `apple/local-spm-mirror.sh`.
- The interface is version 0.4.0, and the implementations declare `exact-yandex-mapkit@^0.4`. Markers without
  `look: "pin"` are drawn exactly as in 0.3.

### Not yet

- The pins, pin clusters and the pop have been compiled (Android) and built for the iOS Simulator, not yet looked at
  on a device or a simulator.

## [0.3.1] - 2026-12-04

### Fixed

- Android: a clustered map of many markers drew no clusters and no markers. Each placemark was given an
  `ImageProvider` of its own (`ImageProvider.fromBitmap` per marker), and a `ClusterizedPlacemarkCollection` of about
  1,900 such placemarks drew nothing on an Android 15 emulator, even after minutes and after moving the map, while
  60 drew. Markers now share one provider per look (ring, glyph, status, night, label, icon), added in one
  `addPlacemarks` batch per look; clusters and badges share theirs too. iOS already shared its images.

### Added

- `texture` (Android 12 and later): the map draws into a TextureView, MapKit's `movable` view, made through the
  same factory `MapView` uses, instead of the SurfaceView `MapView` makes. A SurfaceView is a window of its own beneath
  the app's, so Exact's `backdrop-filter` over the map (frosted controls, a floating tab bar) sampled nothing there and
  showed only its tint; a TextureView is recorded with the page, and the blur is of the map's tiles. Read once, when
  the view is made; older Android keeps the SurfaceView, as nothing blurs there.
- `logoInset`: lifts Yandex's logo that many dp (Android) or points (iOS) above the map's bottom edge, for a map
  that runs under a floating bar (the app's own on Android, UITabBar on iOS), so the logo stays in view. On iOS it
  comes with the `exact-yandex-mapkit-ios` Swift package 0.3.1 (revision `b0ab9d7`), which `apple/exact.json` now
  names; MapKit takes the padding in the map window's pixels on both platforms.

## [0.3.0] - 2026-11-23

### Added

- Markers in a new look, on Android and iOS. A marker that sets any of `ring`, `glyph` or `icon` is drawn as a
  paper disc inside a neutral ink ring, with a centre glyph in its status's colour:
  - `ring` is the ring's style, for power: `thin`, `thick`, `halo` (thick with an outer halo) or `split` (half thin,
    half thick).
  - `glyph` is the glyph's shape: `fill`, `ring`, `bar` or `dashed`. By default it follows `status`: free is a filled
    disc, busy a thick ring, offline a ring with a bar, and unknown a dashed ring, so a colour-blind reader loses
    nothing.
  - The status colours are fixed, the same in day and night: free `#0A8754`, busy `#B86E00`, offline `#A8321A` and
    unknown `#7C838D`. `night` swaps only the paper and the ink. More status names are understood (`in_use`,
    `maintenance`, `ok`, `tight`, `short` and others); see the README.
  - Clusters of styled markers are a paper disc with an ink ring and the count, plus a green dot when any marker in
    the cluster is free.
- Logo pins: a marker's `icon` is a `data:image/…;base64,…` image or an `https://` URL. The icon is drawn inside
  the ring, and the status glyph moves to the lower right. URLs download in the background (5 s timeouts, at most
  1 MB), and the marker is redrawn in place when its icon arrives.
- `badges`: a JSON array of `{id, lat, lng, text, tone}`. Each badge is a small text pill above its point, never
  clustered, with its dot and border in `tone`'s colour (a status name, `ok`/`tight`/`short`, `accent` or
  `#rrggbb`). A badge on a marker's point sits just above the marker. Tapping a badge raises `badgePress {id}`.
- `polylineDash`: draws the route dashed, for an estimated line. `polylineWidth` sets its width (default `5`).
- `cameraChange` now carries `bounds {n, s, e, w}`, the visible region in degrees, so an app can keep only the
  badges or markers in view.
- The example shows all of it: ring styles per power tier, a data and a URL logo pin, six arrival badges, an
  estimated route, the visible bounds, and a switch back to the classic markers.
- `test/web.test.mjs` checks that the Kotlin and Swift colour tables, status names, ring styles and glyphs agree,
  and that the interface declares the new props, event and shapes.

### Changed

- The iOS Swift package is published at
  [github.com/softwhere-uz/exact-yandex-mapkit-ios](https://github.com/softwhere-uz/exact-yandex-mapkit-ios):
  `0.2.0` at `ff058fd`, `0.3.0` at the revision `apple/local-spm-mirror.sh --print` reports. Apps no longer need
  `local-spm-mirror.sh` before `bun exact.mjs lock`, and the example's EAS build no longer runs it. The script stays,
  to reproduce a revision before it is published.
- `YandexCamera` has a required `bounds` field, and the implementations now declare `exact-yandex-mapkit@^0.3`.
  Markers without `ring`, `glyph` or `icon` are drawn exactly as in 0.2, so existing apps keep their look.

## [0.2.0] - 2026-11-22

### Added

- iOS: `yandex-map` in Swift, backed by YandexMapsMobile 4.45.0-lite. It mirrors the Android implementation: the
  same props and defaults, the same `markerPress`, `cameraChange` and `mapPress` payloads, markers drawn in code with
  the same colours, clustering with `YMKClusterizedPlacemarkCollection` (a tap on a cluster zooms in), the route
  polyline, the camera fit, night mode and the user location layer.
- `apple/ExactYandexMapKitIOS`, a Swift package holding that map code and Yandex's own xcframework archive (the one
  the CocoaPods pod downloads) as a checksummed `binaryTarget`, with the podspec's frameworks and libraries (plus
  Metal and IOSurface) as link settings. The map code lives there because Yandex's framework hides its symbols and
  Exact links Swift packages into one dynamic library. `apple/exact.json` names it in `swiftPackages`;
  `apple/YandexMapModule.swift` adapts its public `YandexMap` to Exact.
- iOS: the Swift package ships MapKit's resource bundle and the `YandexMapsMobileSwiftResources` class MapKit
  looks for, as Yandex's own Swift package does (the CocoaPods pod copies that bundle into the app instead). This was
  a precaution; it did not cause the launch crash listed under Fixed.
- `apple/PrivacyInfo.xcprivacy`: required-reason declarations for the APIs Yandex's binary imports.
- `apple/local-spm-mirror.sh`, which serves that Swift package from a local git repository under its intended public
  URL until it is published, with a reproducible revision.
- `apple/typecheck.sh`, a quick build of the Swift package and typecheck of the adapter on a Mac.
- `example/`: an iOS host, `Package.resolved`, and an EAS custom build that makes an iOS Simulator app
  (`eas build --platform ios --profile simulator`).
- `example/.ci/smoke-ios-simulator.sh`: the EAS build also launches the app on the worker's own simulator and uploads
  two screenshots, the app's log and any crash report as a build artifact.

### Fixed

- iOS: the app stopped at launch with "Map should have size > 0". The first camera fit ran once the view had a size,
  but before MapKit's own window had one. The fit now waits for the map window's size (`YMKMapSizeChangedListener`).

### Changed

- `example/tools/pack-package.mjs` points the example's dependency at the tarball of the current version.
- `example/` pins `eas-cli` and `expo-modules-autolinking` as development dependencies, for EAS Build.

### Not yet

- The Swift package's repository (`github.com/softwhere-uz/exact-yandex-mapkit-ios`) was not published yet, so an
  app needed `local-spm-mirror.sh` before `bun exact.mjs lock`. (It was published later, with 0.3.0.)
- The iOS map has run on an iOS 26 simulator (EAS build `e8eb902d`), not yet on a phone.
- `config.ios.apiKey`: on iOS the key comes only from the `apiKey` prop, and a release build without one is not
  refused.

## [0.1.0] - 2026-11-22

### Added

- `yandex-map`, an Expo Exact package view backed by Yandex MapKit 4.45.0-lite on Android.
- Props: `apiKey`, `lat`, `lng`, `zoomLevel`, `markers` (JSON), `markersVersion`, `selectedId`,
  `clustering`, `clusterRadius`, `clusterMinZoom`, `showUser`, `night`, `polyline` (encoded
  polyline5), `polylineColor`, `fitKey` and `fitPadding`.
- Events: `markerPress {id}`, `cameraChange {lat, lng, zoom}` and `mapPress {lat, lng}`.
- Clustering with `ClusterizedPlacemarkCollection`. Marker and cluster icons are drawn in code:
  a ring in the category colour and a status dot.
- A route polyline, the user location layer (when `showUser` is set and the location permission
  is granted), and a camera fit to the route or markers when `fitKey` changes.
- `config.android.apiKey`, an environment variable that a release build requires
  (`yandex-mapkit-key-missing`).
- A static web box that stands in for the map.
- `example/`, YandexMapDemo: 32 stations around Tashkent, a route and a selection.

### Not yet

- iOS (YandexMapsMobile in Swift).
- A real map on the web.
