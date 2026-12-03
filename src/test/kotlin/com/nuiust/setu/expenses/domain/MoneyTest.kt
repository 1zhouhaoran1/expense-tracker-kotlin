package com.nuiust.setu.expenses.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class MoneyTest {

    @ParameterizedTest
    @CsvSource(
        "12, 1200, 12.00",
        "12.3, 1230, 12.30",
        "12.34, 1234, 12.34",
        "0, 0, 0.00",
        "0.05, 5, 0.05"
    )
    fun `parses decimal amounts into integer cents`(input: String, expectedCents: Long, expectedText: String) {
        val money = Money.parse(input)
        assertEquals(expectedCents, money.cents)
        assertEquals(expectedText, money.toDecimalString())
    }

    @Test
    fun `adds money without floating point error`() {
        val total = Money.parse("0.10") + Money.parse("0.20")
        assertEquals(30L, total.cents)
        assertEquals("0.30", total.toDecimalString())
    }

    @Test
    fun `formats with CNY prefix`() {
        assertEquals("CNY 12.34", Money.parse("12.34").display())
    }

    @Test
    fun `rejects more than two decimal places`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("12.345") }
    }

    @Test
    fun `rejects negative amounts`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("-1.00") }
    }

    @Test
    fun `rejects non-numeric amounts`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("abc") }
    }

    @Test
    fun `rejects blank amounts`() {
        assertThrows(IllegalArgumentException::class.java) { Money.parse("  ") }
    }

    @Test
    fun `parses the maximum supported amount`() {
        assertEquals(Long.MAX_VALUE, Money.parse("92233720368547758.07").cents)
    }

    @Test
    fun `rejects amounts beyond the supported range with an actionable message`() {
        val ex = assertThrows(IllegalArgumentException::class.java) { Money.parse("92233720368547758.08") }
        assertEquals(true, ex.message!!.contains("range"))
    }

    @Test
    fun `addition that would overflow throws instead of wrapping`() {
        // Regression: two max-range amounts used to wrap into a small negative
        // total (CNY 9.98 for ~1.8e17 yuan) with exit code 0.
        val max = Money.parse("92233720368547758.07")
        assertThrows(ArithmeticException::class.java) { max + Money.parse("0.01") }
    }

    @Test
    fun `subtraction and multiplication that would overflow throw`() {
        assertThrows(ArithmeticException::class.java) { Money(Long.MIN_VALUE) - Money(1) }
        assertThrows(ArithmeticException::class.java) { Money(Long.MAX_VALUE) * 2 }
    }

    @Test
    fun `ofMajorUnits rejects overflow`() {
        assertThrows(ArithmeticException::class.java) { Money.ofMajorUnits(Long.MAX_VALUE) }
    }

    @Test
    fun `renders the extreme negative value correctly`() {
        // Regression: kotlin.math.abs(Long.MIN_VALUE) is negative, which used
        // to produce a malformed decimal string.
        assertEquals("-92233720368547758.08", Money(Long.MIN_VALUE).toDecimalString())
    }
}
