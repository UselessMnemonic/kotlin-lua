import kotlin.text.unicode.*

@OptIn(ExperimentalUnicodeApi::class)
fun box(): String {
    if ("ΟΣ ΟΣΑ İ".lowercase() != "ος οσα i\u0307") return "context"
    if ("straße".uppercase() != "STRASSE") return "expansion"
    if ("\uD801\uDC00".lowercase() != "\uD801\uDC28") return "supplementary"
    if ("\uD800a\uDC00".uppercase() != "\uD800A\uDC00") return "surrogates"
    val text = "a😀z"
    if (text.codePointAt(1).code != 0x1f600 || text.codePointBefore(3).size != 2) return "index"
    if (buildString { text.forEachCodePoint { appendCodePoint(it) } } != text) return "append"
    return "OK"
}
