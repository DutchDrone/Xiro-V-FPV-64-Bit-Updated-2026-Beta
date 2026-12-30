package nl.xiro.xplorerv.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRangeTest {
    @Test
    fun parsesContentRangeAndMatchesResumeOffset() {
        val parsed = HttpRange.parse("bytes 42-119/120")
        assertEquals(42L, parsed!!.start)
        assertEquals(119L, parsed.end)
        assertEquals(120L, parsed.total)
        assertTrue(HttpRange.matchesOffset("bytes 42-119/120", 42L))
        assertFalse(HttpRange.matchesOffset("bytes 0-119/120", 42L))
        assertFalse(HttpRange.matchesOffset(null, 42L))
        assertNull(HttpRange.parse("items 1-2/3"))
    }
}
