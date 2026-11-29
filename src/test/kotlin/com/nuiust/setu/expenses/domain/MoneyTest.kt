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
}
