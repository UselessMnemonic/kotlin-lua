import kotlin.time.DurationUnit

fun box(): String {
    check(DurationUnit.values().size == 7)
    check(DurationUnit.values()[0] == DurationUnit.NANOSECONDS)
    check(DurationUnit.values()[6] == DurationUnit.DAYS)
    check(DurationUnit.valueOf("SECONDS") == DurationUnit.SECONDS)
    check(DurationUnit.DAYS.name == "DAYS")
    check(DurationUnit.MICROSECONDS < DurationUnit.MILLISECONDS)
    return "OK"
}
