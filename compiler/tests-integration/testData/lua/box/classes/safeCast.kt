interface Entry
open class Base
class Item : Base(), Entry

class Source {
    var calls = 0
    fun next(value: Any?): Any? {
        calls++
        return value
    }
}

fun box(): String {
    val source = Source()
    val item = Item()
    val success = source.next(item) as? Entry
    val failure = source.next(Base()) as? Entry
    val empty = source.next(null) as? Item?
    val ok = success === item && failure == null && empty == null && source.calls == 3
    return if (ok) "OK" else "FAIL"
}
