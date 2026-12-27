import kotlin.reflect.KProperty
import kotlin.reflect.KProperty0
import kotlin.reflect.KProperty1

open class Source(var value: Int) {
    open val result: Int get() = value
}

class DoubleSource : Source(2) {
    override val result get() = value * 2
}

private var calls = 0
private fun select(source: Source): Source {
    calls++
    return source
}

private val count get() = calls
private val Source.next get() = result + 1
private fun name(property: KProperty<*>) = property.name
private fun use(read: (Source) -> Int, source: Source) = read(source)

fun box(): String {
    val source = DoubleSource()
    val bound: KProperty0<Int> = select(source)::result
    val unbound: KProperty1<Source, Int> = Source::result
    if (bound.get() != 4 || name(bound) != "result" || bound.name != "result") return "bound"
    source.value = 3
    if (bound() != 6 || unbound.get(source) != 6 || use(unbound, source) != 6) return "dispatch"
    if (Source::next.invoke(source) != 7 || source::next.get() != 7) return "extension"
    if (::count.get() != 1 || ::count.name != "count") return "capture"
    return "OK"
}
