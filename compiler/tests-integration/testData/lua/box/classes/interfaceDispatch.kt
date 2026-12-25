interface Value {
    val number: Int
    fun read() = number + 1
}

interface Left : Value
interface Right : Value

class Diamond(override var number: Int) : Left, Right

interface Extra {
    fun read() = 10
}

class Combined(override val number: Int) : Value, Extra {
    override fun read() = super<Value>.read() + super<Extra>.read()
}

fun throughInterface(value: Value) = value.read()

fun box(): String {
    val d = Diamond(1)
    d.number = 2
    return if (throughInterface(d) == 3 && throughInterface(Combined(4)) == 15) "OK" else "FAIL"
}
