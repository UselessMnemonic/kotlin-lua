open class Label(val n: Int) {
    override fun toString() = "label=$n"
}
class Sub : Label(7)
class More : Label(8) {
    override fun toString() = "[${super.toString()}]"
}
class Counting {
    var calls = 0
    override fun toString(): String {
        calls++
        return "count=$calls"
    }
}
fun text(x: Any?) = x.toString()
fun <T> render(x: T) = "<$x>"
fun box(): String {
    val x: Any = Sub()
    if (x.toString() != "label=7" || text(x) != "label=7" || render(x) != "<label=7>") return "dispatch"
    if (text(null) != "null" || text(false) != "false" || render(More()) != "<[label=8]>") return "values"
    val count = Counting()
    if ("$count/${count.calls}/$count" != "count=1/1/count=2") return "order"
    if (text(9007199254740993L) != "9007199254740993") return "long"
    if (text(ULong.MAX_VALUE) != "18446744073709551615" || render(UInt.MAX_VALUE) != "<4294967295>") return "unsigned"
    return "OK"
}
