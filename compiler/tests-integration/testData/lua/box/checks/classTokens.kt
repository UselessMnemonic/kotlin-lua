private class Receiver {
    fun combine(value: String) = value
    suspend fun fetch(value: String) = value
}

private var count = 0
private fun receiver(): Receiver {
    count++
    return Receiver()
}

fun box(): String {
    val bound = receiver()::combine::class
    check(count == 1)
    check(bound == Function1::class)
    check(Receiver::combine::class == Function2::class)
    check(receiver()::fetch::class == bound)
    check(count == 2)
    check(Receiver::fetch::class == Function2::class)
    check(::Receiver::class == Function0::class)
    check(bound.isInstance(::Receiver))
    return "OK"
}
