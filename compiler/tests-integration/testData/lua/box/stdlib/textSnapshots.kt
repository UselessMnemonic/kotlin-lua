fun box(): String {
    val source = StringBuilder("b\u0000\u03A9b")
    val chars: CharSequence = source
    val list = chars.toList()
    val mutable = chars.toMutableList()
    val set = chars.toSet()
    val hashSet = chars.toHashSet()
    source[0] = 'x'
    check(list.size == 4 && list[0] == 'b' && list[1] == '\u0000' && list[2] == '\u03A9')
    mutable.add('q')
    check(mutable.size == 5 && mutable[0] == 'b' && list.size == 4)
    check(set.size == 3 && set.iterator().next() == 'b' && '\u0000' in hashSet)
    check("".toSet().isEmpty() && "z".toList()[0] == 'z')
    val destination = arrayListOf('!')
    check(chars.toCollection(destination) === destination && destination[1] == 'x')

    val byKey = "abc".associateBy { it == 'x' }
    check(byKey.size == 1 && byKey[false] == 'c')
    val byCode = chars.associateBy({ it.code }, { it })
    check(byCode[0] == '\u0000' && byCode[937] == '\u03A9')
    val codes = chars.associateWith { it.code }
    check(codes['x'] == 120 && codes['\u0000'] == 0)
    val map = mutableMapOf('!' to 1)
    check(chars.associateTo(map) { it to it.code } === map && map['!'] == 1)
    check(chars.associate { it to if (it == 'b') null else it.code }.containsKey('b'))

    val groups = chars.groupBy { it == '\u0000' }
    check(groups[false]!![1] == '\u03A9' && groups[true]!![0] == '\u0000')
    val transformed = chars.groupBy({ it == 'x' }, { it.code })
    check(transformed[false]!![1] == 937)
    val existing = mutableMapOf(false to mutableListOf(-1))
    check(chars.groupByTo(existing, { it == 'x' }, { it.code }) === existing)
    check(existing[false]!![1] == 0 && existing[true]!![0] == 'x'.code)
    return "OK"
}
