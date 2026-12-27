private lateinit var text: String
private fun ready() = ::text.isInitialized

var message: String
    get() = if (ready()) text else "empty"
    set(value) { text = value }

val String.result get() = this + message

fun box(): String {
    if (ready() || message != "empty") return "early"
    message = "K"
    if (!ready()) return "late"
    return "O".result
}
