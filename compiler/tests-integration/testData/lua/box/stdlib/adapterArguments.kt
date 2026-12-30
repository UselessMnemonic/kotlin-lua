private fun <T> applyTo(value: T, transform: (T) -> T): T = transform(value)
private fun <T> ordered(first: T, second: T, compare: (T, T) -> Boolean) = compare(first, second)
private fun Char.add(offset: Int): Char = this + offset
private fun next(value: Char) = value + 1

fun box(): String {
    if (!ordered<Char?>('a', 'b') { a, b -> a == 'a' && b == 'b' }) return "comparison"
    if (applyTo<Char?>(null) { it ?: 'a' } != 'a') return "nullable"
    if (applyTo('a', ::next) != 'b') return "reference"
    val bound = 'a'::add
    if (bound(2) != 'c') return "bound receiver"
    val increment: (UInt) -> UInt = { it + 1u }
    if (increment(1u) != 2u || applyTo(2u, increment) != 3u) return "unsigned"
    return "OK"
}
