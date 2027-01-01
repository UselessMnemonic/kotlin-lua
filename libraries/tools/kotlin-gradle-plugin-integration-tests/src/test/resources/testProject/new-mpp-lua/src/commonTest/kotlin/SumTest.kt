import kotlin.test.Test
import kotlin.test.assertEquals

class SumTest {
    @Test
    fun usesPlatformOffset() {
        assertEquals(40 + offset(), sum())
    }
}
