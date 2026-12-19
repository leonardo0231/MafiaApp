package ir.saate.sefr
import sefr.*
import org.junit.Test
import org.junit.Assert.*

class EventsTest {
    @Test fun publicCues() {
        val v=Game().view(1)
        assertNull(cue(v))
        assertEquals("quiet",cue(v.copy(phase=Phase.DAWN,result="دیشب کسی از بازی خارج نشد")))
        assertEquals("morning",cue(v.copy(phase=Phase.DAWN,result="خروج")))
        assertEquals("mob",cue(v.copy(phase=Phase.END,result="مافیا برنده شد")))
        assertEquals(10,lines.size)
    }
    @Test fun persianInput() {
        assertEquals("192.168.1.2",digits("۱۹۲.١٦٨.۱.۲"))
        assertTrue(nameOK(cleanName("  کیان  ")))
        assertFalse(nameOK("   "))
    }
}
