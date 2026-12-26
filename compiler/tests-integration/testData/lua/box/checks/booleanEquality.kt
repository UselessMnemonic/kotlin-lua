fun same(a: Boolean?, b: Boolean?) = a == b
fun different(a: Boolean?, b: Boolean?) = a != b
fun matches(a: Boolean?, b: Boolean) = a == b && b == a
fun box(): String {
    if (!same(null, null) || same(null, false) || same(true, null)) return "null"
    if (!different(null, false) || !different(true, false) || different(false, false)) return "inequality"
    if (!matches(true, true) || !matches(false, false) || matches(null, false)) return "mixed"
    if (same(true, false) != false || different(true, false) != true) return "boolean"
    return "OK"
}
