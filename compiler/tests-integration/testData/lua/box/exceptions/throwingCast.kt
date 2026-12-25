interface Entry
class Item : Entry

fun cast(value: Any?) = value as Entry
fun nullable(value: Any?) = value as Entry?

fun failure(value: Any?): Int = try {
    cast(value)
    0
} catch (e: NullPointerException) {
    1
} catch (e: ClassCastException) {
    2
}

fun box(): String {
    val item = Item()
    val ok = cast(item) === item && nullable(null) == null && failure(null) == 1 && failure(7) == 2
    return if (ok) "OK" else "FAIL"
}
