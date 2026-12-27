import kotlin.reflect.KProperty

private var providers = 0

private class Slot {
    var token: KProperty<*>? = null
    var content: String? = null

    operator fun provideDelegate(owner: Nothing?, property: KProperty<*>): Slot {
        providers++
        token = property
        return this
    }

    operator fun getValue(owner: Nothing?, property: KProperty<*>): String? =
        if (token === property && property.name == "value") content else "bad token"

    operator fun setValue(owner: Nothing?, property: KProperty<*>, next: String?) {
        if (token === property) content = next
    }
}

private var value by Slot()
private val initial = value

fun box(): String {
    if (providers != 1 || initial != null) return "init"
    value = "OK"
    val result = value
    value = null
    if (value != null || providers != 1) return "reset"
    return result ?: "setter"
}
