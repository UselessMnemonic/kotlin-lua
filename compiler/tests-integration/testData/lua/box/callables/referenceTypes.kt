import kotlin.reflect.*

private fun answer() = 42
private class Cell(var number: Int) {
    val fixed get() = number
    var hidden = 5
        private set
}

private fun callable(value: Any?) = value is KCallable<*>
private fun function(value: Any?) = value is KFunction<*>
private fun property(value: Any?) = value is KProperty<*>
private fun mutable(value: Any?) = value is KMutableProperty<*>
private fun zero(value: Any?) = value is KProperty0<*>
private fun one(value: Any?) = value is KProperty1<*, *>
private fun writer(value: Any?) = value as? KMutableProperty0<*>

fun box(): String {
    val lambda = { 42 }
    if (callable(lambda) || function(lambda) || callable(null) || property(false)) return "ordinary"
    val callback: () -> Int = ::answer
    if (!function(callback) || callback() != 42) return "widened"
    val f: Any = ::answer
    if (!callable(f) || !function(f) || property(f) || (f as KCallable<*>).name != "answer") return "function"
    val cell = Cell(1)
    val bound = cell::number
    if (mutable(cell::hidden)) return "visibility"
    if (!callable(bound) || function(bound) || !property(bound) || !mutable(bound)) return "bound"
    if (!zero(bound) || one(bound) || writer(bound)?.get() != 1) return "arity"
    if (!one(Cell::number) || zero(Cell::number) || writer(Cell::number) != null) return "unbound"
    if (mutable(cell::fixed) || writer(cell::fixed) != null || !one(Cell::fixed)) return "read only"
    return "OK"
}
