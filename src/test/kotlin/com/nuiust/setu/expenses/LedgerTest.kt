package com.nuiust.setu.expenses

import com.nuiust.setu.expenses.cli.CliException
import com.nuiust.setu.expenses.storage.ExpenseStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class LedgerTest {

    @TempDir
    lateinit var tempDir: Path

    private fun ledger() = Ledger(
        store = ExpenseStore(tempDir.resolve("expenses.txt")),
        categoryPath = tempDir.resolve("categories.txt")
    )

    @Test
    fun `adds expense and persists it across reload`() {
        val ledger = ledger()
        val expense = ledger.addExpense("12.34", "groceries", "weekly shop", "2026-11-28")
        assertEquals("12.34", expense.amount.toDecimalString())

        val reloaded = ledger()
        assertEquals(1, reloaded.listExpenses().size)
        assertEquals("12.34", reloaded.report(month = "2026-11").total.toDecimalString())
    }

    @Test
    fun `filters expenses by month and category`() {
        val ledger = ledger()
        ledger.addExpense("10.00", "groceries", "shop", "2026-01-15")
        ledger.addExpense("20.00", "dining", "dinner", "2026-02-15")
        ledger.addExpense("5.00", "groceries", "snack", "2026-02-20")

        assertEquals(2, ledger.listExpenses(month = "2026-02").size)
        assertEquals(1, ledger.listExpenses(month = "2026-01").size)
        assertEquals(1, ledger.listExpenses(category = "dining").size)
        assertEquals(3, ledger.listExpenses(category = "food").size)
        assertEquals("25.00", ledger.report(month = "2026-02").total.toDecimalString())
    }

    @Test
    fun `rolls child category spend into parent`() {
        val ledger = ledger()
        ledger.addExpense("10.00", "groceries", "shop", "2026-01-15")
        ledger.addExpense("20.00", "dining", "dinner", "2026-01-16")
        val totals = ledger.totalsByCategory()
        assertEquals("30.00", totals["food"]!!.toDecimalString())
        assertEquals("10.00", totals["groceries"]!!.toDecimalString())
    }

    @Test
    fun `supports date range reports`() {
        val ledger = ledger()
        ledger.addExpense("1.00", "food", "a", "2026-01-01")
        ledger.addExpense("2.00", "food", "b", "2026-02-01")
        ledger.addExpense("4.00", "food", "c", "2026-03-01")
        val result = ledger.report(from = "2026-01", to = "2026-02")
        assertEquals(2, result.count)
        assertEquals("3.00", result.total.toDecimalString())
    }

    @Test
    fun `rejects invalid amount input`() {
        val ledger = ledger()
        assertThrows(CliException::class.java) {
            ledger.addExpense("not-money", "food", "bad", "2026-01-01")
        }
    }

    @Test
    fun `adds new category and persists hierarchy`() {
        val ledger = ledger()
        assertTrue(ledger.addCategory("pets", "other"))
        assertTrue(ledger.categories().contains("pets"))
        val reloaded = ledger()
        assertTrue(reloaded.categories().contains("pets"))
    }

    @Test
    fun `reports unknown parent as a CLI error, not an unexpected crash`() {
        // Regression: CategoryTree's require() used to leak through Main as
        // "Unexpected error" (exit 1) instead of an actionable CLI error (exit 2).
        val ledger = ledger()
        assertThrows(CliException::class.java) {
            ledger.addCategory("snacks", "no-such-parent")
        }
    }

    @Test
    fun `rejects invalid date and month at the service boundary`() {
        val ledger = ledger()
        assertThrows(CliException::class.java) {
            ledger.addExpense("1.00", "food", "bad date", "2026-02-30")
        }
        assertThrows(CliException::class.java) { ledger.report(month = "2026-13") }
        assertThrows(CliException::class.java) { ledger.listExpenses(month = "not-a-month") }
    }

    @Test
    fun `persists a category whose name contains a pipe across reload`() {
        val ledger = ledger()
        ledger.addExpense("9.99", "home|garden", "hose", "2026-03-05")
        val reloaded = ledger()
        assertTrue(reloaded.categories().contains("home|garden"))
        assertEquals(1, reloaded.listExpenses(category = "home|garden").size)
        assertEquals("9.99", reloaded.report(month = "2026-03").total.toDecimalString())
    }
}
