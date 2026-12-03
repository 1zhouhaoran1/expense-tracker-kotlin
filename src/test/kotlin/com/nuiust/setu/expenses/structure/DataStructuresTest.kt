package com.nuiust.setu.expenses.structure

import com.nuiust.setu.expenses.domain.Expense
import com.nuiust.setu.expenses.domain.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class DataStructuresTest {

    @Test
    fun `category tree traverses descendants depth first`() {
        val tree = CategoryTree()
        tree.add("food")
        tree.add("groceries", "food")
        tree.add("dining", "food")
        tree.add("takeaway", "dining")

        assertEquals(listOf("food", "dining", "takeaway", "groceries"), tree.withDescendants("food"))
        assertEquals(2, tree.depthOf("takeaway"))
        assertEquals(0, tree.depthOf("food"))
        assertEquals(listOf("dining", "groceries"), tree.childrenOf("food"))
        assertEquals(4, tree.size())
    }

    @Test
    fun `category tree rejects unknown parent and duplicates`() {
        val tree = CategoryTree()
        assertTrue(tree.add("food"))
        assertFalse(tree.add("food"))
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException::class.java) {
            tree.add("groceries", "missing")
        }
    }

    @Test
    fun `category tree lookup is case insensitive`() {
        val tree = CategoryTree()
        tree.add("Food")
        assertTrue(tree.contains("food"))
        assertEquals(listOf("food"), tree.withDescendants("FOOD"))
    }

    @Test
    fun `monthly index supports ordered range queries and totals`() {
        val index = MonthlyIndex()
        index.add(expense("2026-01-15", "12.00"))
        index.add(expense("2026-02-10", "8.50"))
        index.add(expense("2026-03-05", "3.00"))
        index.add(expense("2026-04-01", "99.00"))

        assertEquals("2026-02", index.months()[1].toString())
        assertEquals(1, index.inMonth(YearMonth.of(2026, 2)).size)
        assertEquals("23.50", index.totalBetween(
            YearMonth.of(2026, 1), YearMonth.of(2026, 3)
        ).toDecimalString())
        assertEquals("8.50", index.totalForMonth(YearMonth.of(2026, 2)).toDecimalString())
        assertEquals(4, index.size())
    }

    @Test
    fun `monthly index rejects reversed range`() {
        val index = MonthlyIndex()
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException::class.java) {
            index.between(YearMonth.of(2026, 3), YearMonth.of(2026, 1))
        }
    }

    @Test
    fun `monthly index removes expenses and drops empty buckets`() {
        val index = MonthlyIndex()
        val first = expense("2026-01-15", "12.00")
        val second = expense("2026-01-20", "5.00")
        index.add(first)
        index.add(second)
        index.add(expense("2026-02-10", "8.50"))

        assertTrue(index.remove(first))
        assertEquals(2, index.size())
        assertEquals(1, index.inMonth(YearMonth.of(2026, 1)).size)

        assertTrue(index.remove(second))
        assertEquals(listOf(YearMonth.of(2026, 2)), index.months())
        assertFalse(index.remove(first))
    }

    private fun expense(date: String, amount: String) = Expense(
        id = date + amount,
        date = LocalDate.parse(date),
        amount = Money.parse(amount),
        category = "food",
        description = "test"
    )
}
