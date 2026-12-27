import kotlin.reflect.KProperty

class Delegate {
    var token: KProperty<*>? = null
    var value = 0

    operator fun provideDelegate(owner: Holder, property: KProperty<*>): Delegate {
        token = property
        value = owner.start
        return this
    }

    operator fun getValue(owner: Holder, property: KProperty<*>): Int {
        if (property !== token || property.name != "count") return -1
        return value
    }

    operator fun setValue(owner: Holder, property: KProperty<*>, next: Int) {
        if (property === token && owner.delegate === this) value = next
    }
}

class Holder(val start: Int) {
    val delegate = Delegate()
    var count by delegate
}

private fun isProperty(value: Any?) = value is KProperty<*>

fun box(): String {
    val first = Holder(3)
    val second = Holder(5)
    if (first.count != 3 || second.count != 5) return "provide"
    first.count++
    if (first.count != 4 || second.count != 5) return "update"
    if (!isProperty(first.delegate.token)) return "metadata"
    if (first.delegate.token !== second.delegate.token) return "token"
    return "OK"
}
