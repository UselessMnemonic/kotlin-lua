@file:Suppress("DEPRECATION", "DEPRECATION_ERROR")

import kotlin.random.Random

fun box(): String {
    val sequence: CharSequence = StringBuilder("AΩ")
    if (sequence.elementAt(1) != 'Ω') return "indexed"
    try {
        sequence.elementAt(2)
        return "missing bounds"
    } catch (_: IndexOutOfBoundsException) {}
    if ("".randomOrNull() != null || "".randomOrNull(Random(1)) != null) return "empty"
    if ("Ω".random() != 'Ω' || "Ω".randomOrNull() != 'Ω') return "singleton"
    val rng = Random(17)
    val expected = Random(17)
    repeat(10) {
        if (sequence.random(rng) != sequence[expected.nextInt(2)]) return "seeded"
        if (sequence.randomOrNull(rng) != sequence[expected.nextInt(2)]) return "nullable"
    }
    if (sequence.sumBy { 2 } != 4 || sequence.sumByDouble { 0.25 } != 0.5) return "sum"
    if ((null as String?).toBoolean() || !"TrUE".toBoolean() || " true".toBoolean()) return "boolean"
    val chars = charArrayOf('A', Typography.mdash, 'B')
    if (String(chars) != "A—B" || String(chars, 1, 1) != "—") return "char array"
    try {
        String(chars, Int.MAX_VALUE, 2)
        return "offset overflow"
    } catch (_: IndexOutOfBoundsException) {}
    if ("árbol".capitalize() != "Árbol" || "Árbol".decapitalize() != "árbol") return "capitalization"
    if ("Straße".toUpperCase() != "STRASSE" || "Ü".toLowerCase() != "ü") return "case"
    if ("ABC".subSequence(start = 1, end = 3) != "BC") return "legacy names"
    return "OK"
}
