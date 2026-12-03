package com.nuiust.setu.expenses

import com.nuiust.setu.expenses.cli.CliException
import com.nuiust.setu.expenses.domain.Expense
import com.nuiust.setu.expenses.domain.Money
import com.nuiust.setu.expenses.storage.ExpenseStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate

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

    @Test
    fun `rejects unknown category filters instead of silently returning nothing`() {
        // Regression: a typo like 'fod' used to return an empty list / zero
        // total with exit 0, indistinguishable from genuinely having no spend.
        val ledger = ledger()
        ledger.addExpense("10.00", "groceries", "shop", "2026-01-15")
        assertThrows(CliException::class.java) { ledger.listExpenses(category = "fod") }
        assertThrows(CliException::class.java) { ledger.report(category = "fod") }
    }

    @Test
    fun `category filters are case insensitive`() {
        val ledger = ledger()
        ledger.addExpense("10.00", "groceries", "shop", "2026-01-15")
        assertEquals(1, ledger.listExpenses(category = "FOOD").size)
        assertEquals("10.00", ledger.report(category = "Food").total.toDecimalString())
    }

    @Test
    fun `rejects reversed month range at the service boundary`() {
        // Regression: MonthlyIndex.between's require() used to leak through
        // Main as "Unexpected error" (exit 1) for direct Ledger callers.
        val ledger = ledger()
        assertThrows(CliException::class.java) { ledger.report(from = "2026-03", to = "2026-01") }
    }

    @Test
    fun `report total overflow is a CLI error, not a wrapped number`() {
        val ledger = ledger()
        ledger.addExpense("92233720368547758.07", "other", "big1", "2026-01-06")
        ledger.addExpense("92233720368547758.07", "other", "big2", "2026-01-07")
        assertThrows(CliException::class.java) { ledger.report(month = "2026-01") }
        assertThrows(CliException::class.java) { ledger.totalsByCategory() }
    }

    @Test
    fun `deletes an expense and persists the removal`() {
        val ledger = ledger()
        val kept = ledger.addExpense("10.00", "groceries", "keep", "2026-01-15")
        val gone = ledger.addExpense("20.00", "dining", "gone", "2026-02-16")
        val removed = ledger.deleteExpense(gone.id)
        assertEquals(gone.id, removed.id)

        val reloaded = ledger()
        assertEquals(listOf(kept.id), reloaded.listExpenses().map { it.id })
        assertEquals("10.00", reloaded.report(month = "2026-01").total.toDecimalString())
        assertEquals(0, reloaded.report(month = "2026-02").count)
    }

    @Test
    fun `delete accepts a unique prefix and rejects unknown or ambiguous ids`() {
        val store = ExpenseStore(tempDir.resolve("expenses.txt"))
        store.save(
            listOf(
                expenseWithId("aaaaaaaa-0000-0000-0000-000000000001", "2026-01-01"),
                expenseWithId("aaaaaaaa-0000-0000-0000-000000000002", "2026-01-02"),
                expenseWithId("bbbbbbbb-0000-0000-0000-000000000003", "2026-01-03")
            )
        )
        val ledger = Ledger(store, tempDir.resolve("categories.txt"))
        assertThrows(CliException::class.java) { ledger.deleteExpense("aaaaaaaa") }
        assertThrows(CliException::class.java) { ledger.deleteExpense("cccccccc") }
        ledger.deleteExpense("bbbbbbbb")
        assertEquals(2, ledger.listExpenses().size)
        ledger.deleteExpense("aaaaaaaa-0000-0000-0000-000000000001")
        assertEquals(1, ledger.listExpenses().size)
    }

    private fun expenseWithId(id: String, date: String) = Expense(
        id = id,
        date = LocalDate.parse(date),
        amount = Money.parse("1.00"),
        category = "food",
        description = "test"
    )
}
