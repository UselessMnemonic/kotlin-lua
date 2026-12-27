import kotlin.reflect.KCallable
import kotlin.reflect.KFunction

private fun nameOf(callable: KCallable<*>) = callable.name
private fun functionName(function: KFunction<*>) = function.name

private fun answer() = 42

class Counter(val seed: Int) {
    fun increment() = seed + 1
}

fun box(): String {
    val bound = Counter(4)::increment
    if (bound.name != "increment" || bound() != 5) return "bound"
    val unbound = Counter::increment
    if (nameOf(unbound) != "increment" || unbound(Counter(1)) != 2) return "unbound"
    if (functionName(::answer) != "answer" || nameOf(::answer) != "answer") return "function"
    if (nameOf(Counter::seed) != "seed") return "property"
    if (nameOf(::Counter) != "<init>") return "constructor"
    return "OK"
}
