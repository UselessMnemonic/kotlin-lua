fun select(flag: Boolean) = if (flag) false else true
fun box() = if (select(false) && !select(true)) "OK" else "FAIL"
