import kotlin.enums.enumEntries

private enum class Empty
private enum class Day { MON, TUE }
private enum class Other { MON, TUE }
private inline fun <reified T : Enum<T>> entries() = enumEntries<T>()

fun box(): String {
    check(enumEntries<Empty>().isEmpty())
    val all = entries<Day>()
    check(all === Day.entries && all === enumEntries<Day>())
    val copy = Day.values()
    copy[0] = Day.TUE
    check(all[0] == Day.MON && all[1] == Day.TUE && all.size == 2)
    val wide: List<Enum<*>> = all
    check(Other.MON !in wide && wide.indexOf(Other.TUE) == -1)
    check(wide.lastIndexOf(Day.TUE) == 1)
    try {
        all[all.size]
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {
        return "OK"
    }
}
