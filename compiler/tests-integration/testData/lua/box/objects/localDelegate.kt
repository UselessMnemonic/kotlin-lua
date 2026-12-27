import kotlin.reflect.KProperty

class Slot(var current: Int) {
    var key: KProperty<*>? = null
    operator fun provideDelegate(owner: Nothing?, property: KProperty<*>): Slot {
        key = property
        return this
    }

    operator fun getValue(owner: Nothing?, property: KProperty<*>): Int =
        if (key === property && property.name == "number") current else -1

    operator fun setValue(owner: Nothing?, property: KProperty<*>, value: Int) {
        if (property === key) current = value
    }
}

fun counter(start: Int): () -> Int {
    var number by Slot(start)
    return { ++number }
}

class Factory {
    fun reader(): () -> Int {
        var number by Slot(11)
        return { ++number }
    }
}

fun box(): String {
    if (Factory().reader()() != 12) return "member"
    val a = counter(3)
    val b = counter(7)
    if (a() != 4 || a() != 5 || b() != 8) return "capture"
    return "OK"
}
