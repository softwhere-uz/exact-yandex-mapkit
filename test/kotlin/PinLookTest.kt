// android/PinLook.kt on a plain JVM (test/kotlin.sh). test/swift/main.swift checks apple/…/PinLook.swift against the
// same table, so both platforms size clusters, round shares, key images and pop alike.
import uz.softwhere.exactyandexmapkit.PinLook
import kotlin.math.abs
import kotlin.system.exitProcess

private var failures = 0

private fun check(name: String, ok: Boolean, detail: Any? = null) {
    if (!ok) failures++
    println("${if (ok) "PASS" else "FAIL"} kotlin $name${if (ok) "" else ": $detail"}")
}

fun main() {
    val tiers = mapOf(1 to 32, 9 to 32, 10 to 38, 49 to 38, 50 to 44, 199 to 44, 200 to 50, 5000 to 50)
    check("cluster diameters follow the count's tier", tiers.all { (n, d) -> PinLook.clusterDiameter(n) == d },
        tiers.keys.map { PinLook.clusterDiameter(it) })
    check("counts over 999 read 999+", PinLook.countLabel(999) == "999" && PinLook.countLabel(1000) == "999+",
        PinLook.countLabel(1000))

    val shares = listOf(Triple(0, 10, 0), Triple(10, 10, 12), Triple(5, 10, 6), Triple(1, 3, 4), Triple(2, 3, 8),
        Triple(1, 100, 1), Triple(99, 100, 11), Triple(1, 24, 1), Triple(3, 24, 2), Triple(0, 0, 0), Triple(7, 5, 12))
    check("free shares round to twelfths, some never none and not all never all",
        shares.all { (f, t, s) -> PinLook.share12(f, t) == s }, shares.map { (f, t, _) -> PinLook.share12(f, t) })

    check("pin text is trimmed to five characters", PinLook.text("  120  ") == "120" && PinLook.text("1234567") == "12345",
        PinLook.text("1234567"))
    check("a pin key holds every input", PinLook.pinKey("free", "120", true, false, true, "") == "p|free|120|true|false|true|",
        PinLook.pinKey("free", "120", true, false, true, ""))
    check("cluster keys repeat for counts that draw alike",
        PinLook.clusterKey(1200, 6, false) == PinLook.clusterKey(4000, 6, false) &&
            PinLook.clusterKey(12, 6, false) == "pc|38|12|6|false", PinLook.clusterKey(12, 6, false))

    val samples = (0..300).map { PinLook.pop(it / 1000.0) }
    check("the pop starts at 0.82 and ends at 1", PinLook.pop(0.0) == 0.82 && PinLook.pop(0.3) == 1.0 && PinLook.pop(1.0) == 1.0,
        listOf(PinLook.pop(0.0), PinLook.pop(0.3)))
    check("the pop overshoots slightly", samples.max() > 1.0 && samples.max() < 1.01, samples.max())
    check("the pop has settled by its end", abs(PinLook.pop(0.299) - 1.0) < 0.005, PinLook.pop(0.299))
    // 1 − 0.18·e^(−17t)·(cos ωt + 17/ω·sin ωt), ω = √150: 0.9459 at 0.1 s.
    check("the pop at 0.1 s", abs(PinLook.pop(0.1) - 0.9459) < 0.0005, PinLook.pop(0.1))

    // The selected pin's caption: whole when it fits, else cut at a word with "…", never inside a grapheme.
    val captions = listOf(
        "Tokbor Chilonzor" to "Tokbor Chilonzor",
        "  Tokbor   Chilonzor  " to "Tokbor Chilonzor",
        "A".repeat(28) to "A".repeat(28),
        "Operetta Teatri Spectre Energy Charging Hub" to "Operetta Teatri Spectre…",
        "Toshkent shahri, Yunusobodskiy tumani" to "Toshkent shahri…",
        "B".repeat(40) to "B".repeat(27) + "…",
        "é".repeat(30) to "é".repeat(27) + "…",
    )
    check("captions fit 28 graphemes, ending in an ellipsis at a word",
        captions.all { (raw, want) -> PinLook.caption(raw) == want }, captions.map { PinLook.caption(it.first) })

    println(if (failures == 0) "all passed" else "$failures failed")
    exitProcess(if (failures == 0) 0 else 1)
}
