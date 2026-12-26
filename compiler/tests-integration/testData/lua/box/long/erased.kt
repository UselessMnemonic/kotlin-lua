class Token
fun nullableHash(a: Any?) = a.hashCode()
fun same(a: Any?, b: Any?) = a == b
fun explicit(a: Any, b: Any?) = a.equals(b)
fun hash(a: Any) = a.hashCode()
fun <T> generic(a: T, b: T) = a == b

fun box(): String {
    val x = 9007199254740993L
    val y = 9007199254740992L + 1L
    if (!same(x, y) || !explicit(x, y) || !generic(x, y) || !x.equals(y)) return "equal"
    if (same(x, y - 1) || same(1L, 1) || same(1, 1L) || explicit(x, null)) return "different"
    if (!same(null, null) || same(null, x) || same(x, null)) return "null"
    if (hash(x) != 2097153 || x.hashCode() != hash(y) || hash(-1L) != 0) return "words"
    if (hash(Long.MIN_VALUE) != -2147483648) return "sign"
    if (!same(Double.NaN, Double.NaN) || same(-0.0, 0.0)) return "numbers"
    if (nullableHash(null) != 0 || nullableHash(y) != hash(x)) return "nullable hash"
    val token = Token()
    if (hash(token) != hash(token) || !same(token, token) || same(token, Token())) return "identity"
    if (hash("abc") != 96354 || hash(true) != 1231) return "shared hash"
    return "OK"
}
