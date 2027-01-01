open class Base(val offset: Int) {
    open fun read(n: Int): Int = offset + n
}

class Derived(n: Int) : Base(n) {
    override fun read(n: Int): Int = super.read(n) + 1
}

class Factory {
    var calls = 0

    fun create(): Base {
        calls += 1
        return Derived(calls)
    }

    fun run(value: Base = create()): Int = value.read(1)
}

fun increment(n: Int) = n + 1
fun Int.twice() = this + this

private fun acceptsAnyArity(value: Any): Boolean =
    value is Function0<*> && (value as? Function1<*, *>) === value && (value as? Function2<*, *, *>) === value

fun box(): String {
    val factory = Factory()
    val bound = factory.create()::read
    val unbound = Base::read
    val make: (Int) -> Base = ::Derived
    if (bound(1) != 3 || bound(2) != 4 || factory.calls != 1) return "capture"
    if (unbound(make(2), 3) != 6) return "dispatch"
    val adapted: () -> Int = factory::run
    if (!acceptsAnyArity(bound) || !acceptsAnyArity(unbound) || !acceptsAnyArity(adapted)) return "arity"
    if (factory.calls != 1 || adapted() != 4 || adapted() != 5) return "defaults"
    val plus: (Int) -> Int = ::increment
    val twice: (Int) -> Int = Int::twice
    return if (twice(plus(2)) == 6) "OK" else "FAIL"
}
