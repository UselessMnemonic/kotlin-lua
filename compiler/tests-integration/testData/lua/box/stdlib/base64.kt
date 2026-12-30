import kotlin.io.encoding.Base64
import kotlin.io.encoding.Base64.PaddingOption

fun box(): String {
    val source = byteArrayOf(-5, -1)
    check(Base64.encode(source) == "+/8=")
    check(Base64.UrlSafe.encode(source) == "-_8=")
    val unpadded = Base64.UrlSafe.withPadding(PaddingOption.ABSENT)
    check(unpadded.encode(source) == "-_8")
    val output = byteArrayOf(1, 2, 3, 4)
    check(unpadded.decodeIntoByteArray("-_8", output, 1) == 2)
    check(output[0] == 1.toByte() && output[1] == source[0] && output[2] == source[1] && output[3] == 4.toByte())
    check(Base64.Mime.decode("Z\r\ng==")[0] == 102.toByte())
    check(Base64.encode(byteArrayOf()) == "")
    check(Base64.decode("AA==")[0] == 0.toByte())
    try {
        Base64.decode("?_8=")
        return "invalid"
    } catch (_: IllegalArgumentException) {
        return "OK"
    }
}
