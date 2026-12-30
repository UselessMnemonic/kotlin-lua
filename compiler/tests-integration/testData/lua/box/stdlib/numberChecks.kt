private fun checkNumber(value: Any) {
    check(value is Number)
    check(Number::class.isInstance(value))
}

private fun checkOther(value: Any?) {
    check(value !is Number)
    check(!Number::class.isInstance(value))
}

fun box(): String {
    checkNumber(Long.MAX_VALUE)
    checkNumber(1)
    checkNumber(1.5)
    checkOther(UInt.MAX_VALUE)
    checkOther(ULong.MAX_VALUE)
    checkOther('A')
    checkOther(false)
    checkOther(null)
    return "OK"
}
