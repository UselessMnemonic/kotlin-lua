import kotlin.time.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds

fun box(): String {
    val source = TestTimeSource()
    val mark = source.markNow()
    val measured = source.measureTimedValue {
        source += 2.milliseconds
        "done"
    }
    check(measured.value == "done" && measured.duration == 2.milliseconds)
    check(mark.elapsedNow() == measured.duration)
    check(source.markNow() - mark == 2.milliseconds)
    check((mark + 3.milliseconds).hasNotPassedNow())
    check(source.measureTime { source += 1.nanoseconds } == 1.nanoseconds)

    val base = TimeSource.Monotonic.markNow()
    check(base + 1.nanoseconds - base == 1.nanoseconds)
    check((base - Duration.INFINITE).hasPassedNow())
    check(measureTimedValue { "OK" }.value == "OK")
    return "OK"
}
