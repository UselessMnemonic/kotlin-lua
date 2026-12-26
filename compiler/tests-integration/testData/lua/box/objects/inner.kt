open class Parent(val seed: Int) {
    val early = read()
    open fun read() = seed
}

class Outer(var n: Int) {
    inner class Child(val delta: Int = n) : Parent(n) {
        constructor(other: Outer) : this(other.n)
        override fun read() = this@Outer.n
        inner class Leaf {
            fun total(): Int {
                val owner = this@Outer
                return owner.n + delta
            }
            fun capture(): () -> Int = { this@Outer.n + this@Child.delta }
        }
    }
}

fun box(): String {
    val a = Outer(2)
    val b = Outer(7)
    val child = a.Child()
    if (child.early != 2 || child.seed != 2) return "super"
    val leaf = a.Child(b).Leaf()
    val read = leaf.capture()
    a.n = 3
    if (child.read() != 3 || child.delta != 2 || leaf.total() != 10 || read() != 10) return "receivers"
    return "OK"
}
