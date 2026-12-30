import kotlin.random.Random

fun box(): String {
    if ((0..3).random(Random(9)) != 0 || ('a'..'d').randomOrNull(Random(2)) != 'd') return "seeded"
    if ((Int.MIN_VALUE..Int.MAX_VALUE).random(Random(0)) != Random(0).nextInt()) return "full int"
    if ((Long.MIN_VALUE..Long.MAX_VALUE).randomOrNull(Random(0)) != Random(0).nextLong()) return "full long"
    if ((0u..UInt.MAX_VALUE).random(Random(0)) != 2360656428u) return "full uint"
    if ((ULong.MAX_VALUE..ULong.MAX_VALUE).randomOrNull(Random(1)) != ULong.MAX_VALUE) return "max ulong"
    if (('x'..'x').random() != 'x' || (1L..1L).randomOrNull() != 1L) return "singleton"
    if ((2..1).randomOrNull() != null || (2u..1u).randomOrNull(Random(1)) != null) return "empty"
    try {
        return "empty char: " + ('b'..'a').random(Random(0))
    } catch (_: NoSuchElementException) {
    }
    if (0.coerceIn(2..4) != 2 || Long.MAX_VALUE.coerceIn(1L..5L) != 5L) return "signed"
    if (UInt.MAX_VALUE.coerceIn(1u..3u) != 3u || 0uL.coerceIn(1uL..3uL) != 1uL) return "unsigned"
    if ('a'.coerceIn('b'..'d') != 'b') return "generic"
    val range: ClosedRange<Double> = 1.0..2.0
    if (!Double.NaN.coerceIn(range).isNaN() || 3.0.coerceIn(1.0..2.0) != 2.0) return "floating"
    try {
        return "empty range: " + 1.coerceIn(2..1)
    } catch (_: IllegalArgumentException) {
    }
    return "OK"
}
