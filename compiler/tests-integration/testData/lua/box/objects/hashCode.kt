open class Key(val id: Int) {
    override fun equals(other: Any?) = other is Key && id == other.id
    override fun hashCode() = id
    fun identity() = super.hashCode()
}
class Child(id: Int) : Key(id)
class Offset : Key(5) {
    override fun hashCode() = super.hashCode() + 1
}
open class Plain
class Derived : Plain() {
    override fun hashCode() = 5150
}
fun baseHash(value: Plain) = value.hashCode()
fun hash(value: Any) = value.hashCode()
fun optional(value: Any?) = value.hashCode()
fun <T> generic(value: T) = value.hashCode()

fun box(): String {
    val a = Key(42)
    val b: Key = Child(42)
    if (a != b || hash(a) != 42 || b.hashCode() != hash(a)) return "erased"
    if (generic(b) != 42 || optional(b) != 42 || optional(null) != 0) return "nullable"
    if (hash(Offset()) != 6 || a.identity() != a.identity()) return "super"
    if (baseHash(Derived()) != 5150) return "inherited Any"
    val p = Plain()
    if (hash(p) != p.hashCode() || hash(p) != generic(p)) return "identity"
    if ("abc".hashCode() != hash("abc") || true.hashCode() != hash(true) || 42.hashCode() != hash(42)) return "typed"
    if (hash(1L) != 1 || hash(true) != 1231 || hash("abc") != 96354) return "primitive"
    return "OK"
}
