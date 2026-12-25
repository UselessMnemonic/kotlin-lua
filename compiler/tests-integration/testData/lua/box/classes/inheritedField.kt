interface Readable {
    val x: Int?
}

interface Mutable {
    var x: Int?
}

open class Base {
    fun x() = 10
    val setX = 11
    var x: Int? = 1
}

open class View : Base(), Readable
class Child : View(), Mutable

fun read(view: Readable) = view.x

fun clear(value: Mutable): Boolean {
    value.x = null
    return value.x == null
}

fun box(): String {
    val child = Child()
    val base: Base = child
    if (read(child) != 1 || !clear(child) || base.x != null) return "FAIL"
    base.x = 7
    return if (child.x == 7 && read(child) == 7 && child.x() == 10 && child.setX == 11) "OK" else "FAIL"
}
