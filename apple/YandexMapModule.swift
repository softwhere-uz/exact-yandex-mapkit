// exact-yandex-mapkit on iOS: the package's one extension, which serves the `yandex-map` view. As
// android/YandexMapModule.kt.
//
// The map itself is in the Swift package apple/ExactYandexMapKitIOS (named in apple/exact.json's `swiftPackages`),
// compiled into the same dynamic library as Yandex's framework; Package.swift says why. This file adapts its public
// `YandexMap` to Exact's package seam: props in, declared events out.
//
// The key: MapKit takes it in code, once per process, before the first map. Exact does not hand a package's
// configuration to its Swift, so the app passes the key to the view as `apiKey` (from its data module, read from an
// environment variable). Without a key the map is still made, so a development build shows the map's frame and
// Yandex's own notice instead of crashing, and the log says why.
//
// Where the Swift package cannot be imported (a destination Yandex ships no slice for, such as macOS), the view is a
// plain box with the map's label, so the rest of the app still builds.
import ExactPackage
import Foundation
import UIKit
#if canImport(ExactYandexMapKitIOS)
import ExactYandexMapKitIOS
#endif

public final class YandexMapModule: NSObject, ExactPackage {
    let context: ExactPackageContext
    private var maps: [String: MapNode] = [:]

    public init(context: ExactPackageContext) {
        self.context = context
        super.init()
    }

    public func later(_ name: String, _ args: [String: Any], preferred: Any?, reply: @escaping ([String: Any]) -> Void) {
        reply(["error": "NotSupportedError"])
    }

    public func view(_ tag: String, id: String, props: [String: String], events: ExactPackageEvents) throws -> ExactPackageView {
        guard tag == "yandex-map" else { throw ExactPackageRefusal("no view \(tag)") }
        let apiKey = (props["apiKey"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let node = MapNode(id: id, apiKey: apiKey, events: events, log: context.log)
        // Forget only this node: a later node may already hold the same id.
        node.ended = { [weak self, weak node] in
            guard let self, let node, self.maps[id] === node else { return }
            self.maps[id] = nil
        }
        maps[id] = node
        try node.setProps(props)
        events.load()
        return node
    }

    public func foreground(_ shown: Bool) {
        if shown { maps.values.forEach { $0.foreground() } }
    }

    public func destroy(_ done: @escaping () -> Void) {
        maps.values.forEach { $0.destroy() }
        maps = [:]
        done()
    }
}

/// One `yandex-map` node.
final class MapNode: ExactPackageView {
    /// Told once when the node is gone, so the module forgets it.
    var ended: () -> Void = {}
    #if canImport(ExactYandexMapKitIOS)
    private let map: YandexMap

    init(id: String, apiKey: String, events: ExactPackageEvents, log: @escaping (String) -> Void) {
        YandexMap.initialize(apiKey: apiKey, log: log) // before the first map, as MapKit requires
        map = YandexMap(id: id, emit: { name, payload in events.emit(name, [payload]) }, log: log)
    }

    var view: ExactPackagePlatformView { map.view }

    func setProps(_ props: [String: String]) throws { map.setProps(props) }

    func foreground() { map.foreground() }

    func destroy() {
        map.destroy()
        ended()
        ended = {}
    }
    #else
    private let box = UIView(frame: .zero)

    init(id: String, apiKey: String, events: ExactPackageEvents, log: @escaping (String) -> Void) {
        log("yandex-map: the iOS map package is not available for this destination, so the map is a plain box")
        box.backgroundColor = UIColor(red: 0.91, green: 0.925, blue: 0.937, alpha: 1)
        box.isAccessibilityElement = true
    }

    var view: ExactPackagePlatformView { box }

    func setProps(_ props: [String: String]) throws { box.accessibilityLabel = props["aria-label"] ?? "Map" }

    func foreground() {}

    func destroy() {
        ended()
        ended = {}
    }
    #endif
}
