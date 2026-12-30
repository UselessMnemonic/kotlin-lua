fun box(): String {
    val closed: ClosedRange<Int> = -1..1
    val open: OpenEndRange<Int> = -1..<2
    val overflow = 1L shl 32
    if (1L !in closed || -1L !in open || 2L in open) return "mixed endpoints"
    if (overflow in closed || -overflow in open || overflow in -1..1) return "wrapping long"
    if (1.toByte() !in 0..1 || 2.toShort() !in 2L..4L) return "widening"
    val bytes = object : ClosedRange<Byte> {
        override val start = Byte.MIN_VALUE
        override val endInclusive = Byte.MAX_VALUE
    }
    if (127 !in bytes || -128 !in bytes || 128 in bytes || -129 in bytes) return "byte"
    val floating: ClosedRange<Double> = -1.0..1.0
    if (0.5f !in floating || Float.NaN in floating) return "floating"

    val unsigned = 0u..UInt.MAX_VALUE
    if (UInt.MAX_VALUE.toULong() !in unsigned || (1uL shl 32) in unsigned) return "unsigned overflow"
    if (1u.toUByte() !in unsigned || 2u.toUShort() !in 2uL..4uL) return "unsigned widening"

    val i: Int? = null
    val c: Char? = 'b'
    val l: Long? = 1L
    val u: UInt? = null
    val ul: ULong? = 2uL
    if (i in 0..1 || c !in 'a'..'c' || l !in 1L..2L) return "nullable"
    if (u in unsigned || ul !in 1uL..2uL) return "nullable unsigned"
    return "OK"
}
