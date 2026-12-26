fun distinct(x: Long, y: Long) = x != y
fun equal(x: Long?, y: Long?) = x == y
fun isLong(value: Any?) = value is Long
fun <T> identity(value: T): T = value
fun compare(x: Long, y: Long) = x < y && y > x && x <= y && y >= x && x.compareTo(y) == -1

fun box(): String {
    val a = 9007199254740992L
    val b = identity(9007199254740993L)
    if (!distinct(a, b) || !compare(a, b) || distinct(b, 9007199254740993L)) return "precision"
    if (!compare(2147483647L, 2147483648L) || !compare(-1L, 0L)) return "order"
    if (!compare(Long.MIN_VALUE, Long.MAX_VALUE) || !compare(4294967295L, 4294967296L)) return "limits"
    if (equal(null, a) || !equal(null, null) || !equal(b, identity(b))) return "nullable"
    if (!isLong(a) || isLong(1) || isLong(null)) return "type"
    return "OK"
}
