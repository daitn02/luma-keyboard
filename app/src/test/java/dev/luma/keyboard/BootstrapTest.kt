package dev.luma.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class BootstrapTest {
    @Test fun unicodeSourceIsPreserved() { assertEquals(9, "Tiếng Việt".count { it.isLetter() }) }
}
