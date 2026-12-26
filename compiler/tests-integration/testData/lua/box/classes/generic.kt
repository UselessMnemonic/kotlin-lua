interface Source<out T> {
    fun read(): T
}

open class Cell<T>(var value: T) : Source<T> {
    override fun read(): T = value
    fun replace(next: T): T {
        val old = value
        value = next
        return old
    }
}

class Next(value: Int) : Cell<Int>(value) {
    override fun read(): Int = super.read() + 1
}

fun <T> fromSource(source: Source<T>): T = source.read()

fun box(): String {
    val cell = Cell<String?>(null)
    if (cell.replace("OK") != null) return "null"
    val next = Next(1)
    if (next.replace(3) != 1 || fromSource(next) != 4) return "override"
    val erased: Any = cell
    if (erased !is Source<*> || erased !is Cell<*>) return "classifier"
    val result = fromSource(cell)
    return if (result == null) "FAIL" else result
}
