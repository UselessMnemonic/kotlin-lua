fun box(): String {
    val capacity = 12
    var reserved = 4
    reserved += 1
    val remaining = capacity - reserved
    return if (remaining == 7 && remaining > 0) "OK" else "FAIL"
}
