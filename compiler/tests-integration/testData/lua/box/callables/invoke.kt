open class Adder(val n: Int) {
    open operator fun invoke(x: Int) = n + x
}

class Increment : Adder(10) {
    override fun invoke(x: Int) = x + 1
}

fun isFunction(value: Any) = value is Function<*>

fun box(): String {
    var adder: Adder = Increment()
    val bound: (Int) -> Int = adder::invoke
    val forward: (Int) -> Int = { adder(it) }
    adder = Adder(4)
    if (isFunction(adder) || !isFunction(bound) || !isFunction(forward)) return "identity"
    if (bound(1) != 2 || forward(1) != 5 || adder(2) != 6) return "receiver"
    return "OK"
}
