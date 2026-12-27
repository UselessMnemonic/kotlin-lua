private data class Key(val n: Int) {
    fun read() = n
    fun other() = n
    fun optional(value: Int = n) = value
}

private fun Key?.nullable() = this?.n
private fun read(key: Key) = key::read
private fun same(a: Any, b: Any) = a == b && a.equals(b) && a.hashCode() == b.hashCode()

fun box(): String {
    val a = Key(3)
    val b = Key(3)
    val ref = a::read
    val other = read(b)
    if (ref === other || ref != other || !same(ref, other)) return "bound"
    if (ref.hashCode() != other.hashCode() || !ref.equals(other)) return "explicit"
    if (ref == a::other || ref == Key(4)::read || same(ref, Key::read)) return "different"
    if (!same(a::n, b::n) || !same(Key::n, Key::n) || !same(Key::read, Key::read)) return "property"
    val none: Key? = null
    if (!same(none::nullable, none::nullable) || same(none::nullable, a::nullable)) return "null"
    val first: () -> Int = a::optional
    val second: () -> Int = b::optional
    if (!same(first, second) || same(first, a::optional)) return "adaptation"
    val lambda = { 1 }
    if (same(lambda, { 1 }) || !same(lambda, lambda) || same(ref, lambda)) return "lambda"
    return "OK"
}
