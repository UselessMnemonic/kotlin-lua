@file:OptIn(kotlin.contracts.ExperimentalContracts::class)

import kotlin.contracts.*

private inline fun once(block: () -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    block()
}

private fun present(value: String?): Boolean {
    contract { returns(true) implies (value != null) }
    return value != null
}

fun box(): String {
    val message: String?
    once { message = "OK" }
    if (!present(message)) return "missing"
    return message
}
