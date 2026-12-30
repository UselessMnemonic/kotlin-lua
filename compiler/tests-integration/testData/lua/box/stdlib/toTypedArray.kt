fun box(): String {
    if (emptyList<String>().toTypedArray().size != 0) return "empty"
    val backing = arrayOf("a", null, "b", null)
    val view: Collection<String?> = backing.asList()
    val snapshot: Array<String?> = view.toTypedArray()
    if (snapshot.size != 4 || snapshot[1] != null || snapshot[2] != "b" || snapshot[3] != null) return "holes"
    backing[0] = "new"
    snapshot[2] = "changed"
    if (snapshot[0] != "a" || backing[2] != "b") return "array alias"

    val list = mutableListOf(1, 2, 3, 4)
    val copied = list.toTypedArray()
    val slice = list.subList(1, 3).toTypedArray()
    list[1] = 10
    if (copied.size != 4 || copied[1] != 2 || slice.size != 2 || slice[0] != 2 || slice[1] != 3) return "list alias"
    val ordered = linkedSetOf("a", "b", "a", null).toTypedArray()
    if (ordered.size != 3 || ordered[0] != "a" || ordered[1] != "b" || ordered[2] != null) return "iteration order"
    return "OK"
}
