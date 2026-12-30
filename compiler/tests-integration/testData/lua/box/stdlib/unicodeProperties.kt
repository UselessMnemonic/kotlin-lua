import kotlin.text.unicode.*

@OptIn(ExperimentalUnicodeApi::class)
fun box(): String {
    val capital = CodePoint(0x10400)
    val small = CodePoint(0x10428)
    if (capital.category != CharCategory.UPPERCASE_LETTER || small !in CharCategory.LOWERCASE_LETTER) return "category"
    if (!capital.isDefined() || CodePoint(0x378).isDefined()) return "defined"
    if (!capital.isUpperCase() || !small.isLowerCase() || !small.isLetter()) return "letter"
    if (capital.lowercaseCodePoint() != small || small.uppercaseCodePoint() != capital) return "single"
    if (small.titlecaseCodePoint() != capital || small.titlecase() != capital.toString()) return "supplementary title"
    val digit = CodePoint(0x1D7CE)
    if (!digit.isDigit() || !digit.isLetterOrDigit() || digit.isLetter()) return "digit"
    if (!CodePoint(0x1F).isISOControl() || !CodePoint(0x2002).isWhitespace() || digit.isWhitespace()) return "space"
    if (!CodePoint(0x1C5).isTitleCase() || capital.isTitleCase()) return "title"
    if (CodePoint(0x130).lowercase() != "i\u0307") return "expanded lower"
    if (CodePoint(0xDF).uppercase() != "SS" || CodePoint(0xDF).titlecase() != "Ss") return "expanded upper"
    if ('\uFF21'.digitToInt(16) != 10 || 15.digitToChar(16) != 'F') return "radix"
    return "OK"
}
