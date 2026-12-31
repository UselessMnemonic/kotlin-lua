import kotlin.reflect.KClass

private interface Marked
private open class Parent : Marked
private class Child : Parent()

private inline fun <reified T : Any> token() = T::class
private fun matches(klass: KClass<*>, value: Any?) = klass.isInstance(value)

fun box(): String {
    val child = Child()
    val parent = Parent::class
    check(parent === token<Parent>() && parent == Parent::class)
    @Suppress("UNSUPPORTED_REFLECTION_API")
    check(parent.simpleName == "Parent" && parent.qualifiedName == null)
    check(parent.toString() == "class Parent")
    check(matches(parent, child) && matches(Marked::class, child))
    check(!matches(Child::class, Parent()) && !matches(parent, null))
    check(matches(NoSuchElementException::class, NoSuchElementException()))
    check(!matches(NoSuchElementException::class, IllegalStateException()))
    check(matches(Int::class, 42) && !matches(Int::class, "42"))
    check(token<Int>() !== token<Double>())
    check(matches(String::class, "x") && !matches(String::class, null))
    check(matches(Char::class, 'a') && !matches(Char::class, 97))
    check(matches(IntArray::class, intArrayOf(1)) && !matches(IntArray::class, arrayOf(1)))
    return "OK"
}
