private val failed = initialize()
private fun initialize(): String {
    record("F")
    throw RuntimeException("failure")
}

fun fail() {}
