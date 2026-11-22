# Changelog

All notable changes to this package are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the package uses
[Semantic Versioning](https://semver.org/).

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
