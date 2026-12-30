import kotlin.reflect.cast
import kotlin.reflect.safeCast

private interface Marker
private class Token : Marker

fun box(): String {
    val token: Any = Token()
    check(Token::class.cast(token) === token)
    check(Marker::class.safeCast(token) === token)
    check(Token::class.safeCast(false) == null)
    check(Token::class.safeCast(null) == null)
    try {
        Token::class.cast(null)
        return "missing ClassCastException"
    } catch (_: ClassCastException) {
        return "OK"
    }
}
