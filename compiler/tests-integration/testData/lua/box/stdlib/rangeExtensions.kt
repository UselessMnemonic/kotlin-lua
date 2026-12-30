private fun progression(): IntProgression = (1..10 step 2)

fun box(): String {
    val ascending = progression()
    check(ascending.last == 9)
    check(ascending.first() == 1 && ascending.last() == 9)
    check(IntRange.EMPTY.firstOrNull() == null && IntRange.EMPTY.lastOrNull() == null)
    var digits = 0
    for (i in ascending.reversed()) digits = digits * 10 + i
    check(digits == 97531)
    digits = 0
    for (i in progression() step 3) digits = digits * 10 + i
    check(digits == 147)
    val descending = 9 downTo 1 step 3
    check(descending.last == 3 && descending.step == -3)
    val empty = 0 until Int.MIN_VALUE
    check(empty.isEmpty())
    try {
        empty step 0
        return "invalid step"
    } catch (_: IllegalArgumentException) {}
    val chars = 'a' until 'f'
    var text = ""
    for (c in (chars step 2).reversed()) text += c
    check(text == "eca")
    val mixed = 2.toByte() until 5.toShort()
    check(mixed.first == 2 && mixed.last == 4)
    val longs = 10L downTo 0L step 3L
    check(longs.last == 1L && longs.reversed().first == 1L)
    check(longs.firstOrNull() == 10L && longs.lastOrNull() == 1L)
    check(chars.first() == 'a' && chars.last() == 'e')
    val decimals = 0.5..2.5
    check(1.0 in decimals && 3.0 !in decimals)
    val words = "a"..<"c"
    check("b" in words && "c" !in words)
    return "OK"
}
