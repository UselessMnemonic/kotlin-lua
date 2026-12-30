import kotlin.random.*

@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val rng = Random(0)
    val signed = Random(0)
    val bytes = rng.nextUBytes(7)
    val expected = signed.nextBytes(7)
    for (i in 0..6) if (bytes[i] != expected[i].toUByte()) return "size $i"
    val unsigned = UByteArray(7) { 255u }
    val buffer = ByteArray(7) { -1 }
    rng.nextUBytes(unsigned, 1, 6)
    signed.nextBytes(buffer, 1, 6)
    for (i in 0..6) if (unsigned[i] != buffer[i].toUByte()) return "range $i"
    rng.nextUBytes(unsigned)
    signed.nextBytes(buffer)
    for (i in 0..6) if (unsigned[i] != buffer[i].toUByte()) return "fill $i"
    return "OK"
}
