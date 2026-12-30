private class Owner {
    var calls = 0
    val item: String? by lazy {
        calls++
        null
    }
}

private val delegated by lazy(LazyThreadSafetyMode.NONE) { "OK" }

fun box(): String {
    val owner = Owner()
    check(owner.calls == 0)
    check(owner.item == null && owner.item == null && owner.calls == 1)
    var attempts = 0
    val result = lazy(LazyThreadSafetyMode.PUBLICATION) {
        attempts++
        if (attempts == 1) error("retry")
        42
    }
    check(!result.isInitialized() && result.toString() == "Lazy value not initialized yet.")
    try {
        return "expected failure, got ${result.value}"
    } catch (e: IllegalStateException) {
        check(e.message == "retry" && !result.isInitialized())
    }
    check(result.value == 42 && result.value == 42 && attempts == 2)
    check(result.isInitialized() && result.toString() == "42")
    val initialized = lazyOf<String?>(null)
    check(initialized.isInitialized() && initialized.value == null)
    val local by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { false }
    check(!local)
    return delegated
}
