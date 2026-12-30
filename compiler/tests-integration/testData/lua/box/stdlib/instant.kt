import kotlin.time.*
import kotlin.time.Duration.Companion.nanoseconds

fun box(): String {
    val epoch = Instant.fromEpochMilliseconds(0)
    check(epoch.toString() == "1970-01-01T00:00:00Z")
    check(Instant.parse("1970-01-01T01:00:00+01:00") == epoch)
    val source = TestTimeSource()
    val clock = source.asClock(epoch)
    source += 1.nanoseconds
    check(clock.now() - epoch == 1.nanoseconds)
    val now = Clock.System.now()
    check(Instant.parse(now.toString()) == now)
    return "OK"
}
