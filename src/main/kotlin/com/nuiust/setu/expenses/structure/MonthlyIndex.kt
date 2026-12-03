package com.nuiust.setu.expenses.structure

import com.nuiust.setu.expenses.domain.Expense
import com.nuiust.setu.expenses.domain.Money
import java.time.YearMonth
import java.util.TreeMap

/**
 * A secondary index over expenses keyed by calendar month.
 *
 * This is the second non-trivial data structure: a [TreeMap] from [YearMonth]
 * to buckets of expenses. A sorted map gives ordered month iteration and
 * efficient range queries (e.g. "from 2026-01 to 2026-03") without scanning
 * every expense, which a plain list could not do.
 */
class MonthlyIndex {

    private val buckets = TreeMap<YearMonth, MutableList<Expense>>()

    fun add(expense: Expense) {
        val month = YearMonth.from(expense.date)
        buckets.getOrPut(month) { mutableListOf() }.add(expense)
    }

    /**
     * Removes an expense by id, keeping the index consistent with the store.
     * A month whose last expense was removed is dropped, so [months] never
     * reports empty buckets. Returns false if the expense was not indexed.
     */
    fun remove(expense: Expense): Boolean {
        val bucket = buckets[YearMonth.from(expense.date)] ?: return false
        val removed = bucket.removeAll { it.id == expense.id }
        if (bucket.isEmpty()) buckets.remove(YearMonth.from(expense.date))
        return removed
    }

    fun clear() {
        buckets.clear()
    }

    fun months(): List<YearMonth> = buckets.keys.toList()

    fun inMonth(month: YearMonth): List<Expense> = buckets[month]?.toList() ?: emptyList()

    /** Inclusive range query, exploiting the sorted key set. */
    fun between(from: YearMonth, to: YearMonth): List<Expense> {
        require(!from.isAfter(to)) { "Range start must not be after its end" }
        return buckets.subMap(from, true, to, true).values.flatten()
    }

    /** Total spend across a set of months, computed by summing money values. */
    fun totalBetween(from: YearMonth, to: YearMonth): Money =
        between(from, to).fold(Money.ZERO) { acc, e -> acc + e.amount }

    fun totalForMonth(month: YearMonth): Money =
        inMonth(month).fold(Money.ZERO) { acc, e -> acc + e.amount }

    fun size(): Int = buckets.values.sumOf { it.size }
}
