enum class Action(val n: Int) {
    FIRST(1),
    NEXT(2) {
        override fun code() = super.code() + 3
        override fun toString() = "second"
    };

    open fun code() = n
    override fun toString() = super.toString()
}

fun box(): String {
    val a = Action.values()
    val b = Action.values()
    if (a === b || a.size != 2 || a[0] !== Action.FIRST) return "values"
    a[0] = Action.NEXT
    if (b[0] !== Action.FIRST || Action.values()[0] !== Action.FIRST) return "copy"
    val next = Action.valueOf("NEXT")
    if (next !== b[1] || next.code() != 5 || next.toString() != "second" || next.name != "NEXT") return "method"
    val number = when (next) {
        Action.FIRST -> 1
        Action.NEXT -> 2
    }
    if (number != 2) return "when"
    if (next <= Action.FIRST || next.compareTo(next) != 0 || next.ordinal != 1) return "order"
    if (Action.FIRST.toString() != "FIRST") return "default"
    try {
        Action.valueOf("second")
        return "missing"
    } catch (e: IllegalArgumentException) {
        return "OK"
    }
}
