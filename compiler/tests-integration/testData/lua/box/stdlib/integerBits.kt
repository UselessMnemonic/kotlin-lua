fun box(): String {
    check(0.countLeadingZeroBits() == 32 && 0.countTrailingZeroBits() == 32)
    check(0L.countLeadingZeroBits() == 64 && 0L.countTrailingZeroBits() == 64)
    check((-1).countOneBits() == 32 && (-1L).countOneBits() == 64)
    check(0.takeHighestOneBit() == 0 && 0L.takeLowestOneBit() == 0L)
    for (i in 0..63) {
        val bit = 1L shl i
        check(bit.countLeadingZeroBits() == 63 - i && bit.countTrailingZeroBits() == i)
        check((bit or 1L).takeHighestOneBit() == bit)
        check((bit or Long.MIN_VALUE).takeLowestOneBit() == bit)
        check(bit.rotateLeft(-i) == 1L && bit.rotateRight(i + 64) == 1L)
    }
    check(Int.MIN_VALUE.rotateLeft(1) == 1)
    check(1.rotateRight(-31) == Int.MIN_VALUE)
    check((-1).toByte().countOneBits() == 8)
    check(1.toShort().rotateRight(1) == Short.MIN_VALUE)
    return "OK"
}
