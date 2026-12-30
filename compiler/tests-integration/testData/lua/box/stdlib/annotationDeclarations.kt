@RequiresOptIn
@Retention(AnnotationRetention.BINARY)
private annotation class Preview

@Preview
private fun previewValue(): Int = 42

@OptIn(Preview::class)
fun box(): String {
    if (previewValue() != 42) return "opt-in"
    if (AnnotationRetention.RUNTIME.name != "RUNTIME") return "retention"
    if (AnnotationTarget.valueOf("FUNCTION") != AnnotationTarget.FUNCTION) return "target"
    if (DeprecationLevel.entries.size != 3) return "deprecation"
    return "OK"
}
