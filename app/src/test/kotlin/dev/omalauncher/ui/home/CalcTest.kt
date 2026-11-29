package dev.omalauncher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcTest {
    private fun calc(s: String) = Calc.evaluate(s)?.let { Calc.format(it, comma = ',' in s) }

    @Test
    fun calculations() {
        assertEquals("4", calc("2+2"))
        assertEquals("102", calc("12*8,5"))
        assertEquals("14", calc("2 + 3 * 4"))
        assertEquals("49", calc("(3+4)^2"))
        assertEquals("512", calc("2^3^2"))
        assertEquals("30", calc("200*15%"))
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("3,5", calc("7÷2,0"))
        assertEquals("-6", calc("2*-3"))
        assertEquals("0.333333333333", calc("1/3"))
    }

    @Test
    fun whatIsNotACalculation() {
        assertNull(calc("42"))
        assertNull(calc("-5"))
        assertNull(calc("+41 79 123 45 67"))
        assertNull(calc("whatsapp"))
        assertNull(calc("2+"))
        assertNull(calc("1/0"))
        assertNull(calc("(2+3"))
    }
}
