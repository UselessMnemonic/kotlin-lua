fun box(): String {
    val source = StringBuilder("a\u0000a")
    val grouping = source.groupingBy { it.code }
    source.append('\u0000')
    val counts = grouping.eachCount()
    check(counts[97] == 2 && counts[0] == 2)
    source.append('c')
    val sums = grouping.fold(0) { sum, char -> sum + char.code }
    check(sums[97] == 194 && sums[99] == 99)
    check("aba".groupingBy { it }.eachCount()['a'] == 2)
    return "OK"
}
