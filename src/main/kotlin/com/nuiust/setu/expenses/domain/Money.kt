package com.nuiust.setu.expenses.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Monetary amount represented as integer minor units (cents) to avoid
 * floating-point rounding errors in financial calculations.
 */
@JvmInline
value class Money(val cents: Long) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(cents + other.cents)

    operator fun minus(other: Money): Money = Money(cents - other.cents)

    operator fun times(factor: Int): Money = Money(cents * factor)

    override fun compareTo(other: Money): Int = cents.compareTo(other.cents)

    /** Renders as a stable, locale-independent decimal string, e.g. "12.34". */
    fun toDecimalString(): String {
        val sign = if (cents < 0) "-" else ""
        val abs = kotlin.math.abs(cents)
        return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
    }

    /** Renders with a CNY prefix, e.g. "CNY 12.34" (ASCII-safe for any terminal). */
    fun display(): String = "CNY ${toDecimalString()}"

    companion object {
        val ZERO = Money(0)

        fun ofMajorUnits(major: Long, minor: Long = 0): Money {
            require(minor in 0..99) { "Minor units must be between 0 and 99" }
            return Money(major * 100 + minor)
        }

        /** Parses a decimal string such as "12", "12.3" or "12.34". */
        fun parse(text: String): Money {
            val trimmed = text.trim()
            require(trimmed.isNotEmpty()) { "Amount must not be blank" }
            val parsed = runCatching { BigDecimal(trimmed) }
                .getOrElse { throw IllegalArgumentException("Invalid amount: $trimmed") }
            require(parsed.scale() in 0..2) { "Amount supports at most two decimal places: $trimmed" }
            val cents = parsed.setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2).longValueExact()
            require(cents >= 0) { "Amount must not be negative: $trimmed" }
            return Money(cents)
        }
    }
}
