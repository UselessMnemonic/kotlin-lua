import kotlin.random.*

fun box(): String {
    val rng = Random(0)
    if (rng.nextUInt() != 2360656428u) return "uint"
    if (rng.nextULong() != 6052466607203981235uL) return "ulong"
    if (rng.nextUInt(13u) != 9u) return "bounded uint"
    if (rng.nextULong(31uL) != 17uL) return "bounded ulong"
    if (rng.nextUInt(0x7ffffff0u, 0x80000010u) != 2147483632u) return "uint sign crossing"
    if (rng.nextULong(0x7ffffffffffffff0uL, 0x8000000000000010uL) != 9223372036854775798uL) return "ulong sign crossing"
    if (rng.nextUInt(0xfffffff0u..UInt.MAX_VALUE) != 4294967285u) return "max uint"
    if (rng.nextULong(0xfffffffffffffff0uL..ULong.MAX_VALUE) != 18446744073709551613uL) return "max ulong"
    try {
        return "empty uint: ${rng.nextUInt(0u)}"
    } catch (_: IllegalArgumentException) {
    }
    try {
        return "empty ulong: ${rng.nextULong(3uL, 3uL)}"
    } catch (_: IllegalArgumentException) {
    }
    return "OK"
}
