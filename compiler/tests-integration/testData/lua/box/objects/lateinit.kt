class Holder {
    fun ready() = ::value.isInitialized
    lateinit var value: String
}

fun box(): String {
    val holder = Holder()
    if (holder.ready()) return "early"
    try {
        return holder.value
    } catch (e: UninitializedPropertyAccessException) {
        if (e.message != "lateinit property value has not been initialized") return "message"
    }
    holder.value = "first"
    if (!holder.ready() || holder.value != "first") return "assigned"
    holder.value = "second"
    if (holder.value != "second" || Holder().ready()) return "storage"

    lateinit var local: String
    fun read() = local
    try {
        return read()
    } catch (e: RuntimeException) {
        local = "OK"
    }
    return read()
}
