fun parse(text: String) = text.toLongOrNull()
fun required(text: String) = text.toLong()

fun box(): String {
    if (parse("") != null || parse("+") != null || parse("-") != null) return "empty"
    if (parse(" 1") != null || parse("1 ") != null || parse("1e2") != null || parse("0x10") != null) return "syntax"
    if (parse("+0009007199254740993") != 9007199254740993L || parse("-0") != 0L) return "sign"
    if (parse("-9223372036854775808") != Long.MIN_VALUE || parse("9223372036854775807") != Long.MAX_VALUE) return "limits"
    if (parse("-9223372036854775809") != null || parse("9223372036854775808") != null) return "overflow"
    if (parse("100000000000000000000") != null) return "multiply"
    val value = -9007199254740993L
    if (required(value.toString()) != value) return "round trip"
    try {
        return required("1_2").toString()
    } catch (e: NumberFormatException) {
        return "OK"
    }
}
