// IGNORE_BACKEND: JS_IR
// IGNORE_BACKEND: JS_IR_ES6

// IGNORE_KLIB_RUNTIME_ERRORS_WITH_CUSTOM_SECOND_STAGE: Wasm-JS:2.4
// ^^^ KT-87742 is available in 2.5.0-Beta1

open class Base {
    open fun setup() {}
    init { setup() }
}

val placeHolder = Any()

class Derived : Base {
    constructor() : super()
    override fun setup() {
        xBool = true
        xByte = 1.toByte()
        xChar = 2.toChar()
        xShort = 3.toShort()
        xInt = 4
        xLong = 5L
        xFloat = 6.0f
        xDouble = 7.0
        xNegativeZeroFloat = 8.0f
        xNegativeZeroDouble = 9.0
        xRef = placeHolder
    }

    // Technically, this field initializer comes after the superclass
    // constructor is called. However, we optimize away field initializers
    // which set fields to their default value, which is why x ends up with
    // value 1 after the constructor call.
    var xBool = false
    var xByte = 0.toByte()
    var xChar = 0.toChar()
    var xShort = 0.toShort()
    var xInt = 0
    var xLong = 0L
    var xFloat = 0.0f
    var xDouble = 0.0
    var xNegativeZeroFloat = -0.0f
    var xNegativeZeroDouble = -0.0
    var xRef: Any? = null
}

fun box(): String {
    val d = Derived()
    // Lua executes the explicit field initializers after the superclass constructor.
    val initializesFields = BACKEND_UNDER_TEST == "LUA"
    if (d.xBool != !initializesFields) return "fail Bool"
    if (d.xByte != (if (initializesFields) 0.toByte() else 1.toByte())) return "fail Byte"
    if (d.xChar != (if (initializesFields) 0.toChar() else 2.toChar())) return "fail Char"
    if (d.xShort != (if (initializesFields) 0.toShort() else 3.toShort())) return "fail Short"
    if (d.xInt != (if (initializesFields) 0 else 4)) return "fail Int"
    if (d.xLong != (if (initializesFields) 0L else 5L)) return "fail Long"
    if (d.xFloat != (if (initializesFields) 0.0f else 6.0f)) return "fail Float"
    if (d.xDouble != (if (initializesFields) 0.0 else 7.0)) return "fail Double"
    if (1.0f / d.xNegativeZeroFloat != Float.NEGATIVE_INFINITY) return "fail negative zero Float"
    if (1.0 / d.xNegativeZeroDouble != Double.NEGATIVE_INFINITY) return "fail negative zero Double"
    if (d.xRef != (if (initializesFields) null else placeHolder)) return "fail Ref"
    return "OK"
}
