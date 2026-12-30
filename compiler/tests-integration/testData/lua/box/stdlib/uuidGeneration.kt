@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

import kotlin.time.Instant
import kotlin.uuid.Uuid

private fun expectUnsupported(generate: () -> Uuid) {
    try {
        error("Unexpected UUID: ${generate()}")
    } catch (_: UnsupportedOperationException) {
    }
}

fun box(): String {
    expectUnsupported { Uuid.random() }
    expectUnsupported { Uuid.generateV4() }
    expectUnsupported { Uuid.generateV7() }
    expectUnsupported { Uuid.generateV7NonMonotonicAt(Instant.fromEpochMilliseconds(0)) }
    val text = "550e8400-e29b-41d4-a716-446655440000"
    return if (Uuid.parse(text).toString() == text) "OK" else "parse"
}
