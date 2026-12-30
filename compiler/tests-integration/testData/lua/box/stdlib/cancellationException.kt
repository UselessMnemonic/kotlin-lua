@file:OptIn(kotlin.coroutines.ExperimentalStdlibCoroutineSupportApi::class)

import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.debug.StackTraceRecoverable

private class Cancelled : CancellationException("cancelled"), StackTraceRecoverable<Cancelled> {
    override fun copyForStackTraceRecovery(): Cancelled = Cancelled()
}

fun box(): String {
    val original = Cancelled()
    val recoverable: StackTraceRecoverable<Cancelled> = original
    val copy = recoverable.copyForStackTraceRecovery() ?: return "missing copy"
    if (copy === original || copy.message != original.message) return "copy"
    val failure = CancellationException(message = "wrapped", cause = copy)
    try {
        throw failure
    } catch (e: CancellationException) {
        if (e !== failure || e.cause !== copy || e.message != "wrapped") return "identity"
    }
    return "OK"
}
