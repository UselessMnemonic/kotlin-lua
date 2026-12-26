object Log {
    var total = 0
    fun mark(n: Int): Int {
        total += n
        return total
    }
}

fun current(): Shared = Shared

object Shared {
    val first = Log.mark(1)
    val same = current() === this
}

class Owner {
    companion object Named {
        val first = Log.mark(10)
    }

    object Nested {
        val first = Log.mark(2)
    }

    val initial = Log.total
}

fun box(): String {
    if (Log.total != 0 || Owner.Nested.first != 2 || Log.total != 2) return "lazy"
    if (Owner().initial != 12 || Owner.first != 12 || Owner.Named !== Owner) return "companion"
    if (Shared.first != 13 || !Shared.same || current() !== Shared) return "identity"
    Owner()
    return if (Log.total == 13) "OK" else "repeat"
}
