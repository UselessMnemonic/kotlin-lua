sealed interface Result {
    data object Empty : Result
    sealed class Payload(val n: Int) : Result {
        class Item(n: Int) : Payload(n)
    }
}

fun read(result: Result?): Int = when (result) {
    null -> -1
    Result.Empty -> 0
    is Result.Payload.Item -> result.n
}

fun box(): String {
    val item: Any = Result.Payload.Item(42)
    if (item !is Result || item !is Result.Payload) return "type"
    if (read(item) != 42 || read(Result.Empty) != 0 || read(null) != -1) return "when"
    return "OK"
}
