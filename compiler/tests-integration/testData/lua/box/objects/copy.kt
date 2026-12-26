class Item(var count: Int)
data class Entry<T>(var key: Int, val label: String, val item: T)

fun box(): String {
    val original = Entry(1, "A", Item(3))
    original.key = 2
    val clone = original.copy()
    if (clone === original || clone != original || clone.item !== original.item) return "shallow"
    val updated = original.copy(label = "B")
    val (key, _, item) = updated
    if (key != 2 || updated.label != "B" || original.label != "A") return "defaults"
    item.count++
    if (original.item.count != 4) return "reference"
    val changed = original.copy(label = "C${original.key++}", key = original.key++)
    if (changed.label != "C2" || changed.key != 3 || original.key != 4) return "order"
    return "OK"
}
