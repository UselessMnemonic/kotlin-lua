private class Preferences(values: MutableMap<String, Any?>) {
    val active: Boolean by values
    var title: String? by values.withDefault { key -> "missing $key" }
}

fun box(): String {
    val values = mutableMapOf<String, Any?>("active" to false)
    val settings = Preferences(values)
    if (settings.active || settings.title != "missing title" || "title" in values) return "lookup"
    settings.title = null
    if ("title" !in values || settings.title != null) return "present null"
    values["title"] = "OK"
    if (settings.title != "OK") return "external write"
    var count: Int by values
    count = 42
    if (values["count"] != 42 || count != 42) return "local write"
    values.remove("count")
    try {
        return "unexpected count $count"
    } catch (_: NoSuchElementException) {}
    return "OK"
}
