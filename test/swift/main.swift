// apple/…/PinLook.swift with a host Swift toolchain (test/swift.sh), against the table test/kotlin/PinLookTest.kt
// checks android/PinLook.kt with, so both platforms size clusters, round shares, key images and pop alike.
import Foundation

var failures = 0

func check(_ name: String, _ ok: Bool, _ detail: Any = "") {
    if !ok { failures += 1 }
    print("\(ok ? "PASS" : "FAIL") swift \(name)\(ok ? "" : ": \(detail)")")
}

let tiers = [1: 32, 9: 32, 10: 38, 49: 38, 50: 44, 199: 44, 200: 50, 5000: 50]
check("cluster diameters follow the count's tier", tiers.allSatisfy { PinLook.clusterDiameter($0.key) == $0.value },
      tiers.keys.sorted().map { PinLook.clusterDiameter($0) })
check("counts over 999 read 999+", PinLook.countLabel(999) == "999" && PinLook.countLabel(1000) == "999+", PinLook.countLabel(1000))

let shares: [(Int, Int, Int)] = [(0, 10, 0), (10, 10, 12), (5, 10, 6), (1, 3, 4), (2, 3, 8), (1, 100, 1), (99, 100, 11),
                                 (1, 24, 1), (3, 24, 2), (0, 0, 0), (7, 5, 12)]
check("free shares round to twelfths, some never none and not all never all",
      shares.allSatisfy { PinLook.share12(free: $0.0, total: $0.1) == $0.2 }, shares.map { PinLook.share12(free: $0.0, total: $0.1) })

check("pin text is trimmed to five characters", PinLook.text("  120  ") == "120" && PinLook.text("1234567") == "12345",
      PinLook.text("1234567"))
check("a pin key holds every input",
      PinLook.pinKey(status: "free", text: "120", accent: true, selected: false, night: true, label: "") == "p|free|120|true|false|true|",
      PinLook.pinKey(status: "free", text: "120", accent: true, selected: false, night: true, label: ""))
check("cluster keys repeat for counts that draw alike",
      PinLook.clusterKey(count: 1200, share12: 6, night: false) == PinLook.clusterKey(count: 4000, share12: 6, night: false) &&
          PinLook.clusterKey(count: 12, share12: 6, night: false) == "pc|38|12|6|false",
      PinLook.clusterKey(count: 12, share12: 6, night: false))

let samples = (0...300).map { PinLook.pop(Double($0) / 1000) }
check("the pop starts at 0.82 and ends at 1", PinLook.pop(0) == 0.82 && PinLook.pop(0.3) == 1 && PinLook.pop(1) == 1,
      [PinLook.pop(0), PinLook.pop(0.3)])
check("the pop overshoots slightly", samples.max()! > 1 && samples.max()! < 1.01, samples.max()!)
check("the pop has settled by its end", abs(PinLook.pop(0.299) - 1) < 0.005, PinLook.pop(0.299))
// 1 − 0.18·e^(−17t)·(cos ωt + 17/ω·sin ωt), ω = √150: 0.9459 at 0.1 s.
check("the pop at 0.1 s", abs(PinLook.pop(0.1) - 0.9459) < 0.0005, PinLook.pop(0.1))

// The selected pin's caption: whole when it fits, else cut at a word with "…", never inside a grapheme.
let captions: [(String, String)] = [
    ("Tokbor Chilonzor", "Tokbor Chilonzor"),
    ("  Tokbor   Chilonzor  ", "Tokbor Chilonzor"),
    (String(repeating: "A", count: 28), String(repeating: "A", count: 28)),
    ("Operetta Teatri Spectre Energy Charging Hub", "Operetta Teatri Spectre…"),
    ("Toshkent shahri, Yunusobodskiy tumani", "Toshkent shahri…"),
    (String(repeating: "B", count: 40), String(repeating: "B", count: 27) + "…"),
    (String(repeating: "e\u{0301}", count: 30), String(repeating: "e\u{0301}", count: 27) + "…"),
]
check("captions fit 28 graphemes, ending in an ellipsis at a word",
      captions.allSatisfy { PinLook.caption($0.0) == $0.1 }, captions.map { PinLook.caption($0.0) })

print(failures == 0 ? "all passed" : "\(failures) failed")
exit(failures == 0 ? 0 : 1)
