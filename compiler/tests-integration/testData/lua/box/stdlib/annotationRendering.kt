import kotlin.reflect.KClass

enum class Entry { FIRST }
annotation class Inner(val code: Char)
annotation class Sample(
    val text: String,
    val number: Double,
    val count: UInt,
    val nested: Inner,
    val klass: KClass<*>,
    val empty: Array<String>,
    val ints: IntArray,
    val entries: Array<Entry>,
    val values: Array<Inner>,
)

fun box(): String {
    val inner = Inner('A')
    val sample = Sample("OK", 1.0, 42u, inner, Inner::class, emptyArray(), intArrayOf(1, 2), arrayOf(Entry.FIRST), arrayOf(inner))
    val expected = "@Sample(text=OK, number=${1.0.toString()}, count=42, nested=@Inner(code=A), klass=class Inner, " +
            "empty=[], ints=[1, 2], entries=[FIRST], values=[@Inner(code=A)])"
    val actual = sample.toString()
    return if (actual == expected) "OK" else actual
}
