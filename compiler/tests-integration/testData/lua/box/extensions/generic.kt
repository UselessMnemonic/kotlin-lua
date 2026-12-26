fun <T> T.identity(): T = this
fun <T, R> T.transform(f: T.() -> R): R = f()
fun Int.combine(n: Int) = this + n
fun Int?.missing() = this == null

fun box(): String {
    val absent: Int? = null
    if (!absent.identity().missing()) return "null"
    var n = 3
    val change = { n = 5; n }
    if (n.combine(change()) != 8) return "order"
    val twice: Int.() -> Int = { this + this }
    return if (n.transform(twice) == 10 && !false.identity()) "OK" else "FAIL"
}
