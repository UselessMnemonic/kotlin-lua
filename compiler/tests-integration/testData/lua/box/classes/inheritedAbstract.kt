interface Root {
    fun read(): Int
}

interface Intermediate : Root

abstract class Parent : Intermediate {
    protected open fun result() = 1
    fun total() = result() + read()
}

class Leaf : Parent() {
    override fun read() = 2
    override fun result() = super.result() + 3
}

fun viaIntermediate(i: Intermediate) = i.read()

fun box(): String {
    val leaf = Leaf()
    return if (viaIntermediate(leaf) == 2 && leaf.total() == 6) "OK" else "FAIL"
}
