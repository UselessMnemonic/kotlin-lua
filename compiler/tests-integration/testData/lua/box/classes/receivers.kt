class Cell(var value: Int) {
    fun add(other: Cell) { value += other.value }
}

class Holder(var cell: Cell) {
    fun replace(): Cell {
        cell = Cell(20)
        return cell
    }
}

fun box(): String {
    val original = Cell(1)
    val holder = Holder(original)
    holder.cell.add(holder.replace())
    holder.cell.value = holder.replace().value + 1
    return if (original.value == 21 && holder.cell.value == 20) "OK" else "FAIL"
}
