open class Key(val id: Int) {
    var comparisons = 0
    override fun equals(other: Any?): Boolean {
        comparisons++
        return other is Key && id == other.id
    }
}
class Child(id: Int) : Key(id)
class Strict(id: Int) : Key(id) {
    override fun equals(other: Any?) = other is Strict && super.equals(other)
}
class Foreign {
    override fun equals(other: Any?) = other is Int && other == 7
}
fun <T> same(a: T, b: T) = a == b
fun explicit(a: Any, b: Any?) = a.equals(b)
fun nullable(a: Key?, b: Key?) = a == b
fun mixed(a: Foreign, b: dynamic) = a == b

fun box(): String {
    val a = Key(1)
    val b: Key = Child(1)
    if (a != b || a === b || a != a || a.comparisons != 2) return "typed"
    if (!same(b, a) || !explicit(b, a) || nullable(null, a) || !nullable(null, null)) return "erased"
    if (!nullable(a, b) || Strict(1) != Strict(1) || Strict(1) == b) return "super"
    val foreign = Foreign()
    val native: dynamic = foreign
    if (!mixed(foreign, 7) || !same<Any>(foreign, 7) || native == 7) return "foreign"
    val nativeKey: dynamic = a
    if (nativeKey != b || nativeKey === b) return "native"
    return "OK"
}
