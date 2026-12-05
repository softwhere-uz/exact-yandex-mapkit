// exact-yandex-mapkit on iOS: the markers of one map, in a YMKClusterizedPlacemarkCollection (or a plain collection
// when clustering is off), plus the selected marker drawn larger, on top and never clustered. As android/MarkerLayer.kt.
//
// MapKit holds every listener weakly; this object is the listener for its collections and clusters, and the map
// keeps it. A tap on a marker reports its id and is consumed, so it never also reaches the map as a press; a tap on a
// cluster zooms in to its markers. A marker whose `icon` loads later is redrawn in place (`iconLoaded`), without
// rebuilding the collection.
//
// Pins (`look: "pin"`) are anchored at their pointer's tip. A pin newly selected pops: its icon scale springs from
// 0.82 to 1 in about 0.3 s (PinLook.pop), stepped by a CADisplayLink, only on the one selected placemark, and not
// under Reduce Motion. When any marker is a pin, clusters are pin clusters, whose arc is the share of free markers
// among the cluster's placemarks (read through each placemark's user data, its marker id).
import UIKit
import YandexMapsMobile

final class MarkerLayer: NSObject, YMKMapObjectTapListener, YMKClusterListener, YMKClusterTapListener {
    private static let selectedZ: Float = 100

    private let root: YMKMapObjectCollection
    private let icons: MarkerIcons
    private let images: IconLoader
    private let onMarker: (String) -> Void
    private let onCluster: ([YMKPoint]) -> Void

    private var clustered: YMKClusterizedPlacemarkCollection?
    private var plain: YMKMapObjectCollection?
    private let selection: YMKMapObjectCollection
    private var specs: [String: MarkerSpec] = [:]
    private var order: [String] = []
    private var placed: [String: YMKPlacemarkMapObject] = [:]
    private var styled = false
    private var pinned = false
    private var night = false
    private var selectedId = ""
    /// The selection pop, while it runs: its display link, the placemark and style it scales, and its first frame.
    private var popLink: CADisplayLink?
    private var popPlacemark: YMKPlacemarkMapObject?
    private var popStyle: YMKIconStyle?
    private var popStart: CFTimeInterval = 0

    init(root: YMKMapObjectCollection, icons: MarkerIcons, images: IconLoader, onMarker: @escaping (String) -> Void, onCluster: @escaping ([YMKPoint]) -> Void) {
        self.root = root
        self.icons = icons
        self.images = images
        self.onMarker = onMarker
        self.onCluster = onCluster
        selection = root.add()
        super.init()
        selection.zIndex = Self.selectedZ
        selection.addTapListener(with: self)
    }

    /// Every marker's position, for a camera fit.
    func points() -> [YMKPoint] {
        order.compactMap { specs[$0] }.map { YMKPoint(latitude: $0.lat, longitude: $0.lng) }
    }

    /// Rebuilds the placemarks: called only when `markers`, `markersVersion`, clustering or night changed.
    func set(_ markers: [MarkerSpec], clustering: Bool, clusterRadius: Double, clusterMinZoom: Int, night nightMode: Bool) {
        specs = Dictionary(markers.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        order = markers.map(\.id)
        styled = markers.contains { $0.styled }
        pinned = markers.contains { $0.pin }
        night = nightMode
        clear()
        let style = YMKIconStyle()
        style.anchor = NSValue(cgPoint: CGPoint(x: 0.5, y: 0.5))
        // A pin is anchored at its pointer's tip.
        let pinStyle = YMKIconStyle()
        pinStyle.anchor = NSValue(cgPoint: CGPoint(x: 0.5, y: icons.pinAnchorY(selected: false, hasLabel: false)))
        let add: () -> YMKPlacemarkMapObject
        if clustering {
            let c = root.addClusterizedPlacemarkCollection(with: self)
            clustered = c
            c.addTapListener(with: self)
            add = { c.addPlacemark() }
        } else {
            let c = root.add()
            plain = c
            c.addTapListener(with: self)
            add = { c.addPlacemark() }
        }
        for spec in markers {
            let placemark = add()
            placemark.geometry = YMKPoint(latitude: spec.lat, longitude: spec.lng)
            placemark.setIconWith(icons.marker(spec, selected: false, night: night, icon: images.get(spec.icon)), style: spec.pin ? pinStyle : style)
            placemark.userData = spec.id
            placed[spec.id] = placemark
        }
        clustered?.clusterPlacemarks(withClusterRadius: clusterRadius, minZoom: UInt(clusterMinZoom))
        select(selectedId, force: true)
    }

    /// Draws `id`'s marker selected (or none for ""). A pin newly selected pops in, unless `force` (a redraw).
    func select(_ id: String, force: Bool = false) {
        if id == selectedId && !force { return }
        selectedId = id
        stopPop()
        selection.clear()
        guard let spec = specs[id] else { return }
        let style = YMKIconStyle()
        style.anchor = NSValue(cgPoint: CGPoint(x: 0.5, y: icons.anchor(spec, selected: true)))
        style.zIndex = NSNumber(value: Self.selectedZ)
        let placemark = selection.addPlacemark()
        placemark.geometry = YMKPoint(latitude: spec.lat, longitude: spec.lng)
        placemark.setIconWith(icons.marker(spec, selected: true, night: night, icon: images.get(spec.icon)), style: style)
        placemark.userData = spec.id
        if spec.pin && !force && !UIAccessibility.isReduceMotionEnabled { pop(placemark, style: style) }
    }

    /// Springs the selected pin's icon scale from PinLook.popFrom to 1 (PinLook.pop), a display-link frame at a
    /// time, on this placemark only, and leaves it at 1.
    private func pop(_ placemark: YMKPlacemarkMapObject, style: YMKIconStyle) {
        style.scale = NSNumber(value: PinLook.popFrom)
        placemark.setIconStyleWith(style)
        popPlacemark = placemark
        popStyle = style
        popStart = 0
        let link = CADisplayLink(target: self, selector: #selector(popFrame(_:)))
        link.add(to: .main, forMode: .common)
        popLink = link
    }

    @objc private func popFrame(_ link: CADisplayLink) {
        guard let placemark = popPlacemark, let style = popStyle, placemark.isValid else { stopPop(); return }
        if popStart == 0 { popStart = link.timestamp }
        let t = link.timestamp - popStart
        let done = t >= PinLook.popSeconds
        style.scale = NSNumber(value: done ? 1 : PinLook.pop(t))
        placemark.setIconStyleWith(style)
        if done { stopPop() }
    }

    /// Ends the pop, leaving its placemark at scale 1. The display link holds this layer until it is invalidated.
    private func stopPop() {
        if let placemark = popPlacemark, let style = popStyle, placemark.isValid {
            style.scale = 1
            placemark.setIconStyleWith(style)
        }
        popLink?.invalidate()
        popLink = nil
        popPlacemark = nil
        popStyle = nil
    }

    /// `src` finished loading: redraws the markers that use it.
    func iconLoaded(_ src: String) {
        guard let image = images.get(src) else { return }
        let style = YMKIconStyle()
        style.anchor = NSValue(cgPoint: CGPoint(x: 0.5, y: 0.5))
        for spec in specs.values where spec.icon == src && !spec.pin { // a pin draws no icon
            guard let placemark = placed[spec.id], placemark.isValid else { continue }
            placemark.setIconWith(icons.marker(spec, selected: false, night: night, icon: image), style: style)
        }
        if let spec = specs[selectedId], spec.icon == src, !spec.pin { select(selectedId, force: true) }
    }

    func clear() {
        stopPop()
        if let c = clustered { root.remove(with: c) }
        if let c = plain { root.remove(with: c) }
        clustered = nil
        plain = nil
        placed = [:]
        selection.clear()
    }

    // MARK: YMKMapObjectTapListener

    func onMapObjectTap(with mapObject: YMKMapObject, point: YMKPoint) -> Bool {
        guard let id = mapObject.userData as? String else { return false }
        onMarker(id)
        return true
    }

    // MARK: YMKClusterListener, YMKClusterTapListener

    func onClusterAdded(with cluster: YMKCluster) {
        let icon = pinned
            ? icons.pinCluster(count: Int(cluster.size), share12: freeShare(cluster), night: night)
            : styled
            ? icons.styledCluster(count: Int(cluster.size), anyFree: anyFree(cluster), night: night)
            : icons.cluster(count: Int(cluster.size), color: clusterColor(cluster))
        cluster.appearance.setIconWith(icon)
        cluster.addClusterTapListener(with: self)
    }

    func onClusterTap(with cluster: YMKCluster) -> Bool {
        onCluster(cluster.placemarks.map(\.geometry))
        return true
    }

    /// Whether any marker in the cluster is free, for the styled cluster's green dot.
    private func anyFree(_ cluster: YMKCluster) -> Bool {
        cluster.placemarks.contains { p in
            guard let id = p.userData as? String, let spec = specs[id] else { return false }
            return Tokens.statusClass(spec.status) == "free"
        }
    }

    /// The share of the cluster's markers that are free, in twelfths, for a pin cluster's arc.
    private func freeShare(_ cluster: YMKCluster) -> Int {
        let placemarks = cluster.placemarks
        let free = placemarks.filter { p in
            guard let id = p.userData as? String, let spec = specs[id] else { return false }
            return Tokens.statusClass(spec.status) == "free"
        }.count
        return PinLook.share12(free: free, total: placemarks.count)
    }

    /// The ring colour of the kind most of the cluster's markers share.
    private func clusterColor(_ cluster: YMKCluster) -> ARGB {
        var kinds: [String: Int] = [:]
        var first: [String] = []
        for p in cluster.placemarks {
            guard let id = p.userData as? String, let kind = specs[id]?.kind else { continue }
            if kinds[kind] == nil { first.append(kind) }
            kinds[kind, default: 0] += 1
        }
        // The most common kind; a tie goes to the kind seen first, so the colour does not flicker between redraws.
        let top = first.max { (kinds[$0] ?? 0) < (kinds[$1] ?? 0) } ?? ""
        return MarkerIcons.kindColor(top)
    }
}
