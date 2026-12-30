private open class Base {
    fun type() = this::class
}
private class Child : Base()

fun box(): String {
    val value: Base = Child()
    var calls = 0
    fun next(): Base { calls++; return value }
    val type = next()::class
    if (calls != 1 || type !== Child::class || type !== value.type()) return "identity"
    if (type.simpleName != "Child" || !type.isInstance(value) || type.isInstance(Base())) return "classifier"
    if (Base().type() !== Base::class) return "base"
    return "OK"
}
