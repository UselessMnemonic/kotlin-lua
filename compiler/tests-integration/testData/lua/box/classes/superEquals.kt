open class Base {
    fun same(other: Base?) = super.equals(other)
}

class Child : Base() {
    fun sameChild(other: Child) = super.equals(other)
}

fun box(): String {
    val c = Child()
    return if (c.same(c) && !c.same(null) && c.sameChild(c) && !c.sameChild(Child())) "OK" else "FAIL"
}
