// EXPECTED: 7
typealias Count = Int
fun box() = remaining(add(10, 2), 5)
fun remaining(end: Count, reserved: Count): Count {
    return end - reserved
}
fun add(x: Int, y: Int) = x + y
