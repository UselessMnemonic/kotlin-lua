class Token(val id: Int)

fun box(): String {
    val first = Token(1)
    val alias = first
    val second = Token(1)
    return if (alias === first && first !== second && first != second &&
        first.equals(alias) && !first.equals(second) && !first.equals(null)
    ) "OK" else "FAIL"
}
