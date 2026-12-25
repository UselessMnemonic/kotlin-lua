open class Base {
    protected open fun read() = 1
    fun invokeRead() = read()
}

interface Reader {
    fun read(): Int
}

open class Child : Base(), Reader {
    public override fun read() = 2
}

open class Middle : Child()

class Leaf : Middle() {
    override fun read() = super.read() + 1
}

fun throughReader(r: Reader) = r.read()

fun box(): String {
    val child = Child()
    val leaf = Leaf()
    val ok = child.invokeRead() == 2 && throughReader(child) == 2 &&
            leaf.invokeRead() == 3 && throughReader(leaf) == 3 && leaf.read() == 3
    return if (ok) "OK" else "FAIL"
}
