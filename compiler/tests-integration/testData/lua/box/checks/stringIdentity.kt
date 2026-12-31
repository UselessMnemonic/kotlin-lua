private fun <T> identical(left: T, right: T): Boolean = left === right
private fun concatenate(text: String): String = text + "!"

fun box(): String {
    val first = concatenate("λ")
    val second = concatenate("λ")
    check(first == second && first !== second)
    check(!identical<Any>(first, second))
    check(!identical<String?>(first, second))
    check(identical<Any?>(first, first))
    check(identical<Any?>("λ!", "λ!"))
    check(identical<Any?>("\uD800", "\uD800"))
    return "OK"
}
