/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaString

// As in Kotlin/JS boxedLong.kt, both words are signed Ints. Only the high
// word carries the sign of the complete value.
@PublishedApi
internal class KLong(val low: Int, val high: Int) {
    override fun toString(): String = longToString(this)
    override fun hashCode(): Int = longHashCode(this)
}

@PublishedApi
internal fun longFromBits(low: Int, high: Int): KLong = KLong(low, high)

@PublishedApi
internal fun longEquals(a: KLong?, b: KLong?): Boolean {
    if (a == null) return b == null
    if (b == null) return false
    return a.low == b.low && a.high == b.high
}

@PublishedApi
internal fun longCompare(a: KLong, b: KLong): Int {
    if (a.high != b.high) return a.high.compareTo(b.high)
    // Flip the sign bit to compare the low halves as unsigned integers.
    return (a.low + -2147483648).compareTo(b.low + -2147483648)
}

@PublishedApi
internal fun longFromInt(value: Int): KLong = KLong(value, value shr 31)

@PublishedApi
internal fun longToInt(value: KLong): Int = value.low

// Kotlin/JS boxedLong.kt, algorithms 1 and 2. Compare the low words
// modulo 2^32, then propagate exactly one carry or borrow.
@PublishedApi
internal fun longAdd(a: KLong, b: KLong): KLong {
    val low = a.low + b.low
    val carry = if (low + -2147483648 < a.low + -2147483648) 1 else 0
    return KLong(low, a.high + b.high + carry)
}

@PublishedApi
internal fun longSubtract(a: KLong, b: KLong): KLong {
    val low = a.low - b.low
    val borrow = if (low + -2147483648 > a.low + -2147483648) 1 else 0
    return KLong(low, a.high - b.high - borrow)
}

@PublishedApi
internal fun longNegate(value: KLong): KLong =
    KLong(-value.low, -value.high - if (value.low == 0) 0 else 1)

@PublishedApi
internal fun longAnd(a: KLong, b: KLong): KLong = KLong(a.low and b.low, a.high and b.high)

@PublishedApi
internal fun longOr(a: KLong, b: KLong): KLong = KLong(a.low or b.low, a.high or b.high)

@PublishedApi
internal fun longXor(a: KLong, b: KLong): KLong = KLong(a.low xor b.low, a.high xor b.high)

@PublishedApi
internal fun longInv(value: KLong): KLong = KLong(value.low.inv(), value.high.inv())

// Like Kotlin/JS, bit 5 selects the word and Int shifts mask the remaining
// distance. Split the cross-word shift so a distance of zero transfers no bits.
// The shifted fields are disjoint, so addition implements OR without a bit loop.
@PublishedApi
internal fun longShl(value: KLong, distance: Int): KLong {
    if (distance and 32 != 0) return KLong(0, value.low shl distance)
    val carry = (value.low ushr 1) ushr (31 - distance)
    return KLong(value.low shl distance, (value.high shl distance) + carry)
}

@PublishedApi
internal fun longShr(value: KLong, distance: Int): KLong {
    if (distance and 32 != 0) return KLong(value.high shr distance, value.high shr 31)
    val carry = (value.high shl 1) shl (31 - distance)
    return KLong((value.low ushr distance) + carry, value.high shr distance)
}

@PublishedApi
internal fun longUshr(value: KLong, distance: Int): KLong {
    if (distance and 32 != 0) return KLong(value.high ushr distance, 0)
    val carry = (value.high shl 1) shl (31 - distance)
    return KLong((value.low ushr distance) + carry, value.high ushr distance)
}

// Adapt Kotlin/JS boxedLong.kt algorithm 3. The low-by-low product
// contributes to both words. The high-by-high term vanishes modulo 2^64.
@PublishedApi
internal fun longMultiply(a: KLong, b: KLong): KLong {
    val a0 = a.low and 65535
    val a1 = a.low ushr 16
    val b0 = b.low and 65535
    val b1 = b.low ushr 16
    val p00 = a0 * b0
    val p01 = a0 * b1
    val p10 = a1 * b0
    val low = p00 + ((p10 + p01) shl 16)
    val middle = (p00 ushr 16) + p01
    val carry = (middle ushr 16) + (((middle and 65535) + p10) ushr 16)
    return KLong(low, a.low * b.high + a.high * b.low + a1 * b1 + carry)
}

@PublishedApi
internal fun longIsZero(value: KLong): Boolean = value.low == 0 && value.high == 0

@PublishedApi
internal fun longDivMod(a: KLong, b: KLong, remainder: Boolean): KLong {
    val dividend = if (a.high < 0) longNegate(a) else a
    val divisor = if (b.high < 0) longNegate(b) else b
    val result = ulongDivMod(dividend, divisor, remainder)
    val negative = if (remainder) a.high < 0 else if (a.high < 0) b.high >= 0 else b.high < 0
    return if (negative) longNegate(result) else result
}

// Unsigned restoring division on the magnitudes, including abs(MIN_VALUE).
// Shift dividend bits into the remainder, replacing them with quotient
// bits in the vacated low positions. No KLong allocation inside the loop.
@PublishedApi
internal fun ulongDivMod(dividend: KLong, divisor: KLong, remainder: Boolean): KLong {
    var qh = dividend.high
    var ql = dividend.low
    var rh = 0
    var rl = 0
    val sign = -2147483648
    var bits = 64
    while (bits > 0) {
        rh = (rh shl 1) + (rl ushr 31)
        rl = (rl shl 1) + (qh ushr 31)
        qh = (qh shl 1) + (ql ushr 31)
        ql = ql shl 1
        if (rh + sign > divisor.high + sign || rh == divisor.high && rl + sign >= divisor.low + sign) {
            val borrow = if (rl + sign < divisor.low + sign) 1 else 0
            rh = rh - divisor.high - borrow
            rl -= divisor.low
            ql++
        }
        bits--
    }
    return if (remainder) KLong(rl, rh) else KLong(ql, qh)
}

// The high word scales exactly by a power of two. Round only when adding
// the unsigned low word, as in Kotlin/JS Long.toNumber().
@PublishedApi
internal fun longToNumber(value: KLong): Double {
    val low = if (value.low < 0) value.low + 4294967296.0 else value.low.toDouble()
    return value.high * 4294967296.0 + low
}

@PublishedApi
internal fun longFromNumber(value: Double): KLong {
    if (value.isNaN()) return KLong(0, 0)
    if (value >= 9223372036854775808.0) return KLong(-1, 2147483647)
    if (value <= -9223372036854775808.0) return KLong(0, -2147483648)
    val magnitude = if (value < 0.0) -value else value
    val high = (magnitude / 4294967296.0).toInt()
    val rest = magnitude - high * 4294967296.0
    // Kotlin toInt saturates. Remove bit 31 before truncating and restore it afterward.
    val low = if (rest >= 2147483648.0) (rest - 2147483648.0).toInt() + -2147483648 else rest.toInt()
    val bits = KLong(low, high)
    return if (value < 0.0) longNegate(bits) else bits
}

// Divide the unsigned magnitude by ten in base 2^16. Each partial
// dividend fits in an Int, even for the magnitude of Long.MIN_VALUE.
@PublishedApi
internal fun longToString(value: KLong?): String {
    if (value == null) return "null"
    return decimalString(value, value.high < 0)
}

private fun decimalString(value: KLong, negative: Boolean): String {
    val magnitude = if (negative) longNegate(value) else value
    var a = magnitude.high ushr 16
    var b = magnitude.high and 65535
    var c = magnitude.low ushr 16
    var d = magnitude.low and 65535
    var result: LuaString? = null
    do {
        b += (a % 10) shl 16
        c += (b % 10) shl 16
        d += (c % 10) shl 16
        val digit = char('0'.code + d % 10)
        result = if (result == null) digit else rawConcat(digit, result)
        a /= 10
        b /= 10
        c /= 10
        d /= 10
    } while ((a or b or c or d) != 0)
    if (negative) result = rawConcat(char('-'.code), result)
    return String(result, false)
}

// Adapt kotlin.text.String.toLongOrNull for decimal input. Accumulate
// negatively because the positive magnitude of MIN_VALUE cannot fit.
// Decimal syntax is ASCII, so reject wide input before reading the digits.
@PublishedApi
internal fun longParse(text: String, throwing: Boolean): Long? {
    val value = if (text.wide) null else parseDecimal(text.bytes)
    if (throwing && value == null) throw NumberFormatException("Invalid number format: '$text'")
    return value
}

private fun parseDecimal(bytes: LuaString): Long? {
    val size = byteLength(bytes)
    if (size == 0) return null
    val first = byte(bytes, 1)
    val negative = first == '-'.code
    var index = if (negative || first == '+'.code) 2 else 1
    if (index > size) return null
    val limit = if (negative) Long.MIN_VALUE else -Long.MAX_VALUE
    var result = 0L
    while (index <= size) {
        val digit = byte(bytes, index) - '0'.code
        if (digit < 0 || digit > 9 || result < -922337203685477580L) return null
        result *= 10
        if (result < limit + digit) return null
        result -= digit
        index++
    }
    return if (negative) result else -result
}

// Mirror Kotlin/JS coreRuntime.equals for the shared numeric representation.
// Kotlin object overrides are dispatched before this fallback.
@PublishedApi
internal fun erasedEquals(a: Any?, b: Any?): Boolean {
    if (a is KUByte) return b is KUByte && a.bits == b.bits
    if (a is KUShort) return b is KUShort && a.bits == b.bits
    if (a is KUInt) return b is KUInt && a.bits == b.bits
    if (a is KULong) return b is KULong && longEquals(a.bits, b.bits)
    if (a is KLong) return b is KLong && longEquals(a, b)
    if (a is Double) {
        if (b !is Double) return false
        if (a != a) return b != b
        return a == b && (a != 0.0 || 1.0 / a == 1.0 / b)
    }
    // Honor eligible foreign __eq handlers without looking up a field named equals.
    val native: dynamic = a
    return native == b
}

@PublishedApi
internal fun longHashCode(value: KLong): Int = value.low xor value.high

@PublishedApi
internal fun erasedHashCode(value: Any?, tableHash: (Any) -> Int): Int {
    if (value == null) return 0
    if (value is Boolean) return if (value) 1231 else 1237
    if (value is Double) return value.toInt()
    return tableHash(value)
}

// Only erased uses need a distinct Kotlin classifier. Arithmetic and
// typed parameters keep the same two words as Long.
internal class KULong(val bits: KLong) {
    override fun toString(): String = ulongToString(bits)
    override fun hashCode(): Int = longHashCode(bits)
}

@PublishedApi
internal fun boxULong(value: KLong?): KULong? = if (value == null) null else KULong(value)

@PublishedApi
internal fun unboxULong(value: KULong?): KLong? = value?.bits

@PublishedApi
internal fun ulongCompare(a: KLong, b: KLong): Int {
    if (a.high == b.high) return longCompare(a, b)
    return (a.high + -2147483648).compareTo(b.high + -2147483648)
}

@PublishedApi
internal fun ulongToString(value: KLong?): String = if (value == null) "null" else decimalString(value, false)

// As in Kotlin/JS boxedLong.toUnsignedNumber, scale the unsigned high
// word exactly before adding the unsigned low word.
@PublishedApi
internal fun ulongToNumber(value: KLong): Double {
    val high = if (value.high < 0) value.high + 4294967296.0 else value.high.toDouble()
    val low = if (value.low < 0) value.low + 4294967296.0 else value.low.toDouble()
    return high * 4294967296.0 + low
}

@PublishedApi
internal fun ulongFromNumber(value: Double): KLong {
    if (value <= 0.0) return KLong(0, 0)
    if (value >= 18446744073709551616.0) return KLong(-1, -1)
    if (value >= 9223372036854775808.0) {
        val rest = longFromNumber(value - 9223372036854775808.0)
        return KLong(rest.low, rest.high + -2147483648)
    }
    return longFromNumber(value)
}

// Class implementations, including String and enum entries, dispatch before this fallback.
@PublishedApi
internal fun erasedCompareTo(a: Any, b: Any): Int {
    if (a is Boolean) return if (a == (b as Boolean)) 0 else if (a) 1 else -1
    if (a is KChar) return a.value.compareTo((b as KChar).value)
    if (a is KLong) return longCompare(a, b as KLong)
    if (a is KULong) return ulongCompare(a.bits, (b as KULong).bits)
    if (a is KUInt) return a.bits.toUInt().compareTo((b as KUInt).bits.toUInt())
    if (a is KUShort) return a.bits.toUShort().compareTo((b as KUShort).bits.toUShort())
    if (a is KUByte) return a.bits.toUByte().compareTo((b as KUByte).bits.toUByte())
    if (a is Double) return a.compareTo(b as Double)
    return (a as Int).compareTo(b as Int)
}

@PublishedApi
internal fun isErasedComparable(value: Any?): Boolean =
    value is Boolean || value is Double || value is Int || value is KChar || value is KLong ||
        value is KULong || value is KUInt || value is KUShort || value is KUByte
