fun box(): String {
    val values = listOf("a", null, "b")
    if (values.joinToString() != "a, null, b") return "nullable"
    if (values.joinToString("|", "[", "]", 2, "more") != "[a|null|more]") return "truncated"
    val result = StringBuilder(":")
    if (listOf(1, 2).joinTo(result, "") { "[$it]" } !== result) return "buffer"
    if (result.toString() != ":[1][2]") return "transform"
    if (emptyList<Int>().joinToString(prefix = "<", postfix = ">") != "<>") return "empty"
    if (listOf('a', 'b').joinToString("") != "ab") return "character"
    if (values.indexOfFirst { it != null } != 0 || values.indexOfLast { it != null } != 2) return "indices"
    if (values.all { it != null } || !values.any { it == null }) return "aggregates"
    return "OK"
}
