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

    /**
     * Deletes an expense by full id or unique id prefix and persists the
     * change. The monthly index is updated in the same operation so reports
     * never include a deleted expense.
     */
    @Suppress("ThrowsCount") // each failure mode gets a specific, actionable message
    fun deleteExpense(idQuery: String): Expense {
        val query = idQuery.trim().lowercase()
        if (query.isEmpty()) throw CliException("Expense id must not be blank")
        val matches = expenses.filter { it.id.lowercase().startsWith(query) }
        if (matches.isEmpty()) {
            throw CliException("No expense matches id '$idQuery'. Run 'list' to see expense ids.")
        }
        if (matches.size > 1) {
            throw CliException("Ambiguous id '$idQuery': matches ${matches.size} expenses; use a longer prefix.")
        }
        val expense = matches.single()
        expenses.remove(expense)
        byMonth.remove(expense)
        store.save(expenses)
        return expense
    }

    fun listExpenses(month: String? = null, category: String? = null): List<Expense> {
        var result = expenses.toList()
        if (month != null) {
            val target = parseMonth(month)
            result = result.filter { YearMonth.from(it.date) == target }
        }
        if (category != null) {
            val keys = categoryKeys(category)
            result = result.filter { it.category in keys }
        }
        return result.sortedWith(compareBy<Expense> { it.date }.thenBy { it.id })
    }

    /** Aggregates spend per category, rolling descendants into their parents. */
    fun totalsByCategory(): Map<String, Money> {
        val buckets = mutableMapOf<String, MutableList<Expense>>()
        expenses.forEach { expense ->
            categories.lineageOf(expense.category).forEach { ancestorOrSelf ->
                buckets.getOrPut(ancestorOrSelf) { mutableListOf() }.add(expense)
            }
        }
        return buckets.mapValues { (_, list) -> sumAmounts(list) }.toSortedMap()
    }

    fun report(
        month: String? = null,
        from: String? = null,
        to: String? = null,
        category: String? = null
    ): ReportResult {
        val selected = when {
            month != null -> byMonth.inMonth(parseMonth(month))
            from != null && to != null -> {
                val start = parseMonth(from)
                val end = parseMonth(to)
                if (start.isAfter(end)) throw CliException("--from must not be after --to")
                byMonth.between(start, end)
            }
            else -> expenses.toList()
        }
        val filtered = if (category == null) selected else {
            val keys = categoryKeys(category)
            selected.filter { it.category in keys }
        }
        val total = sumAmounts(filtered)
        val byCategory = filtered.groupBy { it.category }
            .mapValues { (_, list) -> sumAmounts(list) }
            .toSortedMap()
        return ReportResult(filtered.size, total, byCategory)
    }

    /**
     * Resolves a category filter to itself plus descendants. An unknown name
     * is an error, not an empty result: a typo must not look like "no spend".
     */
    private fun categoryKeys(category: String): List<String> {
        val key = category.trim().lowercase()
        if (!categories.contains(key)) {
            throw CliException("Unknown category '$category'. Run 'categories' to see the available names.")
        }
        return categories.withDescendants(key)
    }

    /** Sums amounts, translating overflow into an actionable CLI error. */
    private fun sumAmounts(items: List<Expense>): Money =
        runCatching { items.fold(Money.ZERO) { acc, e -> acc + e.amount } }
            .getOrElse { throw CliException("Total exceeds the supported amount range") }
}

// Stateless parsing helpers live at file level: they use no Ledger state,
// so they are not methods of the service class.

private fun parseDate(text: String): LocalDate =
    runCatching { LocalDate.parse(text) }.getOrElse {
        throw CliException("Invalid date '$text'; expected ISO format YYYY-MM-DD")
    }

private fun parseMonth(text: String): YearMonth =
    runCatching { YearMonth.parse(text) }.getOrElse {
        throw CliException("Invalid month '$text'; expected ISO format YYYY-MM")
    }

data class ReportResult(
    val count: Int,
    val total: Money,
    val byCategory: Map<String, Money>
)
