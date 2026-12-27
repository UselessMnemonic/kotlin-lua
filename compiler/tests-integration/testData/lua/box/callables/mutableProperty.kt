import kotlin.reflect.KMutableProperty0
import kotlin.reflect.KMutableProperty1

open class Cell {
    open var value: Int? = null
}

class Tracked : Cell() {
    var writes = 0
    override var value: Int? = null
        set(next) {
            writes++
            field = next
        }
}

private var selections = 0
private fun select(cell: Cell): Cell {
    selections++
    return cell
}

private var text = "before"

fun box(): String {
    val first = Tracked()
    var chosen: Cell = first
    val bound: KMutableProperty0<Int?> = select(chosen)::value
    chosen = Cell()
    bound.set(7)
    if (first.writes != 1 || bound.get() != 7 || chosen.value != null) return "bound"
    val unbound: KMutableProperty1<Cell, Int?> = Cell::value
    unbound.set(first, null)
    if (first.writes != 2 || bound() != null || selections != 1) return "dispatch"
    if (unbound.name != "value" || unbound.get(first) != null) return "metadata"
    val reference = ::text
    reference.set("OK")
    return reference()
}
