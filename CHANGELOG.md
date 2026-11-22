# Changelog

All notable changes to this package are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the package uses
[Semantic Versioning](https://semver.org/).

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

- The Swift package's repository (`github.com/softwhere-uz/exact-yandex-mapkit-ios`) is not published, so an app needs
  `local-spm-mirror.sh` before `bun exact.mjs lock`.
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
