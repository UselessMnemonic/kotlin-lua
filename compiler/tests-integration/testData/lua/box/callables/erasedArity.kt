// KL-014 tests callability, including for arities beyond the fixed JVM function interfaces.
private fun zero() {}
private fun one(x: Any) {}
private fun many(
    a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int, h: Int,
    i: Int, j: Int, k: Int, l: Int, m: Int, n: Int, o: Int, p: Int,
    q: Int, r: Int, s: Int, t: Int, u: Int, v: Int, w: Int,
) {}

private inline fun <reified T> accepts(value: Any): Boolean =
    value is T && (value as T) === value && (value as? T) === value

private fun checkArity(value: Any): Boolean {
    if (value !is Function0<*> || (value as Function1<*, *>) !== value) return false
    if ((value as? Function23<*, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *>) !== value) return false
    return accepts<Function0<*>>(value) && accepts<Function1<*, *>>(value) &&
            accepts<Function23<*, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *, *>>(value)
}

fun box(): String {
    if (!checkArity(::zero)) return "zero"
    if (!checkArity(::one)) return "one"
    if (!checkArity(::many)) return "many"
    if (accepts<Function0<*>>(42)) return "non-callable"
    return "OK"
}
