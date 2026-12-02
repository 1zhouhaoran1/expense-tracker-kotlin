package com.nuiust.setu.expenses

import com.nuiust.setu.expenses.cli.CliException
import com.nuiust.setu.expenses.domain.Expense
import com.nuiust.setu.expenses.domain.Money
import com.nuiust.setu.expenses.storage.CategoryStore
import com.nuiust.setu.expenses.storage.ExpenseStore
import com.nuiust.setu.expenses.structure.CategoryTree
import com.nuiust.setu.expenses.structure.MonthlyIndex
import java.nio.file.Path
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Application service coordinating the domain model, the two data structures
 * and the persistence layer. Keeping this logic out of the CLI makes it
 * independently testable.
 */
class Ledger(
    private val store: ExpenseStore,
    categoryPath: Path? = null
) {

    private val expenses = mutableListOf<Expense>()
    private val categoryStore: CategoryStore? = categoryPath?.let { CategoryStore(it) }
    private val categories: CategoryTree = categoryStore?.load() ?: CategoryTree()
    private val byMonth = MonthlyIndex()

    init {
        reload()
    }

    /** Rebuilds the in-memory indexes from disk. */
    fun reload() {
        expenses.clear()
        byMonth.clear()
        store.load().forEach { expense ->
            expenses.add(expense)
            byMonth.add(expense)
            if (!categories.contains(expense.category)) categories.add(expense.category)
        }
    }

    @Suppress("ThrowsCount") // validation errors are intentionally specific
    fun addExpense(
        amountText: String,
        categoryText: String,
        descriptionText: String,
        dateText: String? = null
    ): Expense {
        val amount = runCatching { Money.parse(amountText) }
            .getOrElse { throw CliException(it.message ?: "Invalid amount") }
        val category = categoryText.trim().lowercase()
        if (category.isEmpty()) throw CliException("Category must not be blank")
        if (!categories.contains(category)) {
            categories.add(category)
            categoryStore?.save(categories)
        }
        val description = descriptionText.trim()
        if (description.isEmpty()) throw CliException("Description must not be blank")
        val date = if (dateText == null) LocalDate.now() else parseDate(dateText)

        val expense = Expense(
            id = UUID.randomUUID().toString(),
            date = date,
            amount = amount,
            category = category,
            description = description
        )
        expenses.add(expense)
        byMonth.add(expense)
        store.save(expenses)
        return expense
    }

    fun addCategory(name: String, parent: String? = null): Boolean {
        val added = runCatching { categories.add(name, parent) }
            .getOrElse { throw CliException(it.message ?: "Invalid category") }
        if (added) categoryStore?.save(categories)
        return added
    }

    fun categories(): List<String> = categories.all()

    fun listExpenses(month: String? = null, category: String? = null): List<Expense> {
        var result = expenses.toList()
        if (month != null) {
            val target = parseMonth(month)
            result = result.filter { YearMonth.from(it.date) == target }
        }
        if (category != null) {
            val keys = categories.withDescendants(category)
            result = result.filter { it.category in keys }
        }
        return result.sortedWith(compareBy<Expense> { it.date }.thenBy { it.id })
    }

    /** Aggregates spend per category, rolling descendants into their parents. */
    fun totalsByCategory(): Map<String, Money> {
        val totals = mutableMapOf<String, Money>()
        expenses.forEach { expense ->
            categories.lineageOf(expense.category).forEach { ancestorOrSelf ->
                totals[ancestorOrSelf] = (totals[ancestorOrSelf] ?: Money.ZERO) + expense.amount
            }
        }
        return totals.toSortedMap()
    }

    fun report(
        month: String? = null,
        from: String? = null,
        to: String? = null,
        category: String? = null
    ): ReportResult {
        val selected = when {
            month != null -> byMonth.inMonth(parseMonth(month))
            from != null && to != null -> byMonth.between(parseMonth(from), parseMonth(to))
            else -> expenses.toList()
        }
        val filtered = if (category == null) selected else {
            val keys = categories.withDescendants(category)
            selected.filter { it.category in keys }
        }
        val total = filtered.fold(Money.ZERO) { acc, e -> acc + e.amount }
        val byCategory = filtered.groupBy { it.category }
            .mapValues { (_, list) -> list.fold(Money.ZERO) { acc, e -> acc + e.amount } }
            .toSortedMap()
        return ReportResult(filtered.size, total, byCategory)
    }

    private fun parseDate(text: String): LocalDate =
        runCatching { LocalDate.parse(text) }.getOrElse {
            throw CliException("Invalid date '$text'; expected ISO format YYYY-MM-DD")
        }

    private fun parseMonth(text: String): YearMonth =
        runCatching { YearMonth.parse(text) }.getOrElse {
            throw CliException("Invalid month '$text'; expected ISO format YYYY-MM")
        }
}

data class ReportResult(
    val count: Int,
    val total: Money,
    val byCategory: Map<String, Money>
)
