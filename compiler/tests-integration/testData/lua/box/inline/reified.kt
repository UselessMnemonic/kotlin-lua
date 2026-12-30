class Cell<T>(val item: T) {
    inline fun <reified R> holds(): Boolean = item is R
    fun holdsInt(): Boolean = holds<Int>()
}

inline fun <reified T> matches(value: Any?): Boolean = value is T
inline fun <reified T> select(value: Any?): T? = value as? T

fun box(): String {
    if (!matches<Int>(4) || matches<Int>("4") || !matches<String>("OK")) return "primitive"
    if (matches<Any>(null) || !matches<Any>(false) || !matches<String?>(null)) return "nullable"
    val flag = select<Boolean>(false)
    if (flag == null || flag || select<Boolean>(0) != null) return "boolean"
    if (!matches<Function0<*>>({ 1 })) return "function"
    val cell = Cell(1)
    if (!cell.holdsInt() || !cell.holds<Int>() || cell.holds<String>()) return "member"
    if (!matches<Cell<String>>(cell) || select<Cell<Int>>(cell) !== cell) return "erasure"
    return "OK"
}
