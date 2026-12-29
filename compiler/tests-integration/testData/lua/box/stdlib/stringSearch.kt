fun box(): String {
    val s = "a\u0000😀.Σa"
    val seq: CharSequence = s
    if (s.indexOf("😀") != 2 || s.indexOf('\uDE00') != 3 || s.indexOf('.') != 4) return "units"
    if (seq.lastIndexOf("a", 2147483647) != 6 || seq.lastIndexOf('a', 5) != 0) return "reverse"
    if (seq.indexOf('a', -1) != 0 || s.lastIndexOf("a", -1) != -1 || s.indexOf("a", 2147483647) != -1) return "bounds"
    if ("\u0000😀" !in s || 'Σ' !in seq || ".*" in seq || 'b' in s) return "literal"
    if (!s.startsWith("😀", 2) || s.startsWith("", -1) || !seq.endsWith('a')) return "ends"
    if (s.indexOf("ςA", ignoreCase = true) != 5 || !s.endsWith("σA", true)) return "case"
    if (s.lastIndexOf("A", ignoreCase = true) != 6 || !seq.startsWith('A', true)) return "fold"
    if (!seq.regionMatches(5, "σA", 0, 2, true) || s.regionMatches(2147483647, "", 0, 0)) return "region"
    if ("".indexOf("") != 0 || s.indexOf("", s.length) != s.length || s.lastIndexOf("") != 6) return "empty"
    val absent: String? = null
    if (!absent.equals(null, true) || absent.equals("", true) || !"Ü".equals("ü", true)) return "equals"
    if ("Σ".compareTo("ς", true) != 0 || "x".compareTo("Xa", true) >= 0) return "compare"
    return "OK"
}
