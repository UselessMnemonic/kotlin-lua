private val unused = record("D")
inline fun invokeNow(action: () -> String) = action()
