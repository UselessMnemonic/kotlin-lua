private interface Selector<T> {
    fun select(value: T): Int
}

private open class Codes : Selector<Char> {
    override fun select(value: Char): Int = value.code
}

private class Subclass : Codes() {
    override fun select(value: Char): Int = super.select(value) + 1
}

private class Nullable : Selector<Char?> {
    override fun select(value: Char?): Int = value?.code ?: -1
}

fun box(): String {
    val codes = Subclass()
    val erased: Selector<Char> = codes
    check(codes.select('a') == 98 && erased.select('b') == 99)
    val optional: Selector<Char?> = Nullable()
    check(optional.select(null) == -1 && optional.select('c') == 99)
    return "OK"
}
