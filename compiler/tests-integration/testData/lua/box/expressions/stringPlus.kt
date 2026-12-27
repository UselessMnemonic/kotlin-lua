class Record {
    var calls = 0
    override fun toString(): String {
        calls++
        return "record"
    }

    operator fun plus(other: String) = other
}

fun join(left: String?, right: Any?) = left + right

fun box(): String {
    val record = Record()
    if ("a" + record + record.calls != "arecord1" || record.calls != 1) return "order"
    if (join(null, false) != "nullfalse" || join("b", null) != "bnull") return "nullable"
    return record + "OK"
}
