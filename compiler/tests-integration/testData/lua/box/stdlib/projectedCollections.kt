fun box(): String {
    val values: MutableCollection<out Number> = mutableListOf(1, 2, 3, 4)
    if (values.remove(7.0)) return "absent"
    if (!values.remove(1)) return "remove"
    if (!values.removeAll(listOf(2, 7))) return "removeAll"
    if (!values.retainAll(listOf(4, 8))) return "retainAll"
    if (values.single() != 4) return "element"
    return "OK"
}
