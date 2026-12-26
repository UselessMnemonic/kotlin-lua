data object Ready {
    data object Nested
    var visits = 0
}

open class Base {
    final override fun toString() = "base"
}
data object Inherited : Base()
data object Custom {
    override fun toString() = "custom"
}

fun box(): String {
    val value: Any = Ready
    val hash = value.hashCode()
    Ready.visits++
    if (value !== Ready || value != Ready || value == Ready.Nested || value.equals(null)) return "identity"
    if (value.hashCode() != hash || hash == Ready.Nested.hashCode()) return "hash"
    if (value.toString() != "Ready" || Ready.Nested.toString() != "Nested") return "names"
    if (Custom.toString() != "custom" || Inherited.toString() != "base") return "override"
    return "OK"
}
