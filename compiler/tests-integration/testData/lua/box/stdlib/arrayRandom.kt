import kotlin.random.Random

@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val empty = intArrayOf()
    empty.shuffle()
    if (empty.randomOrNull() != null || empty.randomOrNull(Random(1)) != null) return "empty"
    try {
        empty.random(Random(1))
        return "expected NoSuchElementException"
    } catch (_: NoSuchElementException) {
    }

    val nullable = arrayOf<String?>("a", null, "b", null)
    if (nullable.random(Random(2)) != null || nullable.randomOrNull(Random(3)) != "b") return "nullable sample"
    nullable.shuffle(Random(9))
    if (nullable.size != 4 || nullable[0] != null || nullable[1] != null || nullable[2] != "b" || nullable[3] != "a") {
        return "nullable shuffle"
    }

    val ints = intArrayOf(0, 1, 2, 3)
    ints.shuffle(Random(9))
    if (ints[0] != 1 || ints[1] != 3 || ints[2] != 2 || ints[3] != 0) return "seeded shuffle"

    val unsigned = uintArrayOf(0u, 1u, 2u, UInt.MAX_VALUE)
    unsigned.shuffle(Random(9))
    if (unsigned.random(Random(6)) != UInt.MAX_VALUE) return "unsigned"

    val singleton = arrayOf("only")
    singleton.shuffle()
    if (singleton.random() != "only" || singleton.randomOrNull() != "only") return "singleton"
    return "OK"
}
