fun decimal(x: Long) = x.toString()

fun box(): String {
    if (decimal(0L) != "0" || decimal(-10L) != "-10") return "sign"
    if (decimal(Long.MIN_VALUE) != "-9223372036854775808") return "minimum"
    if (decimal(Long.MAX_VALUE) != "9223372036854775807") return "maximum"
    val odd = 9007199254740993L
    if ("value=$odd!" != "value=9007199254740993!") return "template"
    if (decimal(-4294967295L) != "-4294967295") return "word"
    return "OK"
}
