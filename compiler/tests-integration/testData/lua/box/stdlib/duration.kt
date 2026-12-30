import kotlin.time.*
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

fun box(): String {
    check(DurationUnit.DAYS.ordinal == 6 && DurationUnit.HOURS < DurationUnit.DAYS)
    check(1.days == 24.hours)
    val duration = 1.minutes + 1500.milliseconds
    check(duration.inWholeMilliseconds == 61500L)
    check(duration.toString(DurationUnit.SECONDS, 2) == "61.50s")
    check(duration.toIsoString() == "PT1M1.500S")
    check(Duration.parse("1m 1.5s") == duration)
    check(Duration.parse("0.1250000000000000s") == 125.milliseconds)
    check(Long.MAX_VALUE.days == Duration.INFINITE)
    return "OK"
}
