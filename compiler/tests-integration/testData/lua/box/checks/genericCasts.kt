@file:Suppress("UNCHECKED_CAST")

private interface Left
private interface Right
private class Both : Left, Right
private class OnlyLeft : Left

private fun <T> read(array: Array<Any?>, index: Int): T = array[index] as T
private fun <T : Any> required(value: Any?): T = value as T
private fun <T : Left> bounded(value: Any?): T? = value as? T
private fun <T> both(value: Any?): T? where T : Left, T : Right = value as? T
private fun <T : Left> checked(value: Any?): T = value as T
private inline fun <reified T> exact(value: Any?): T? = value as? T

fun box(): String {
    val values = arrayOf<Any?>(null, false, 42)
    if (read<Int?>(values, 0) != null || read<Boolean>(values, 1) || read<Int>(values, 2) != 42) return "storage"
    try {
        required<Any>(null)
        return "null"
    } catch (_: NullPointerException) {}
    val x = Both()
    if (bounded<Left>(x) !== x || bounded<Left>(42) != null) return "upper bound"
    if (both<Both>(OnlyLeft()) != null || both<Both>(x) !== x) return "intersection"
    try {
        checked<Left>(false)
        return "wrong class"
    } catch (_: ClassCastException) {}
    if (exact<Both>(OnlyLeft()) != null) return "reified"
    return "OK"
}
