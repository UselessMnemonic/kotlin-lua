private interface Unary<T> : (T) -> T
private typealias Transform = (Int) -> Int
private interface IntUnary : Transform
private open class Scale : Unary<Int>, IntUnary {
    override fun invoke(x: Int) = x * 2
    operator fun invoke() = 7
}
private class Inherited : Scale()
private class Derived : Scale() {
    override fun invoke(x: Int) = x + 1
}

private fun apply(f: (Int) -> Int) = f(3)
private fun accepts(value: Any) = value is Function<*> && value is Function2<*, *, *>
private fun reflected(value: Any) = value is kotlin.reflect.KCallable<*>

fun box(): String {
    val base: Scale = Derived()
    if (apply(base) != 4 || base(3) != 4 || base() != 7) return "override"
    if (!accepts(base) || reflected(base)) return "membership"
    if (apply(Scale()) != 6) return "diamond"
    if (apply(Inherited()) != 6) return "inherited"
    return "OK"
}
