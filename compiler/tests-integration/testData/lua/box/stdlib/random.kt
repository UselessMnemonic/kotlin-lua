import kotlin.random.Random

fun box(): String {
    // Values from the same seeded XorWowRandom sequence on Kotlin/JVM.
    val rng = Random(42)
    if (rng.nextInt() != 972016666) return "int"
    if (rng.nextInt(16) != 6) return "power of two"
    if (rng.nextInt(-25, 48) != -23) return "bounded int"
    if (!rng.nextBoolean()) return "boolean"
    if (rng.nextLong() != 4994053466947955232L) return "long"
    if (rng.nextLong(3L, 100L) != 7L) return "bounded long"
    if (rng.nextDouble() != 0.18360383903895205) return "double"
    if (rng.nextFloat().toDouble() != 0.5926209688186646) return "float"
    val bytes = rng.nextBytes(7)
    val expected = byteArrayOf(-58, 19, 45, -84, -65, 90, 75)
    for (i in expected.indices) if (bytes[i] != expected[i]) return "byte $i"
    if (Random(-0x1234567890ABCDEFL).nextLong() != -4898600995665596264L) return "long seed"
    if (Random(-3).nextBits(0) != 0) return "zero bits"
    if (Random.Default.nextInt(7) !in 0..6) return "default"
    if (Random.nextDouble(1.0, 1.0000000000000002) != 1.0) return "exclusive upper bound"
    try {
        rng.nextInt(0)
        return "empty range"
    } catch (_: IllegalArgumentException) {
        return "OK"
    }
}
