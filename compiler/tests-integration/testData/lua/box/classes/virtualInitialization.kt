class Child(n: Int) : Base(n + 1) {
    override fun read() = super.read() + 10
}

open class Base(val value: Int) {
    val initial = read()
    open fun read() = value
    fun same(other: Base) = this === other
}

fun throughBase(base: Base) = base.read()

fun box(): String {
    val child = Child(2)
    val ok = child.initial == 13 && child.value == 3 && throughBase(child) == 13 && child.same(child)
    return if (ok) "OK" else "FAIL"
}
