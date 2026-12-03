package com.nuiust.setu.expenses

import com.nuiust.setu.expenses.cli.CliException
import com.nuiust.setu.expenses.cli.Command
import com.nuiust.setu.expenses.cli.CommandParser
import java.io.IOException
import java.nio.file.Path

/**
 * Entry point for the expense-tracker CLI.
 *
 * The data directory can be overridden with the EXPENSE_DATA_DIR environment
 * variable; by default data lives under ./data. This keeps generated data out
 * of version control and lets tests use isolated directories.
 */
fun main(args: Array<String>) {
    val parser = CommandParser()
    try {
        // Construction loads the stores, so it must sit inside the error
        // boundary: a corrupt data file gets a clean one-line message, not
        // a raw stack trace.
        val dataDir = System.getenv("EXPENSE_DATA_DIR")?.let { Path.of(it) } ?: Path.of("data")
        val ledger = Ledger(
            store = com.nuiust.setu.expenses.storage.ExpenseStore(dataDir.resolve("expenses.txt")),
            categoryPath = dataDir.resolve("categories.txt")
        )
        val command = parser.parse(args)
        execute(ledger, command)
    } catch (e: CliException) {
        System.err.println("Error: ${e.message}")
        System.exit(2)
    } catch (e: IOException) {
        System.err.println("Data file error: ${e.message}")
        System.exit(1)
    } catch (e: Exception) {
        System.err.println("Unexpected error: ${e.message}")
        System.exit(1)
    }
}

private fun execute(ledger: Ledger, command: Command) {
    when (command) {
        is Command.Add -> {
            val expense = ledger.addExpense(
                command.amount, command.category, command.description, command.date
            )
            println("Added expense ${expense.id} on ${expense.date}: ${expense.amount.display()} " +
                "for ${expense.category} - ${expense.description}")
        }
        is Command.ListExpenses -> {
            val items = ledger.listExpenses(command.month, command.category)
            if (items.isEmpty()) {
                println("No expenses found.")
            } else {
                items.forEach { e ->
                    println("${e.id.take(8)} | ${e.date} | ${e.amount.display().padStart(9)} | " +
                        "${e.category.padEnd(16)} | ${e.description}")
                }
                println("Total: ${items.size} expense(s)")
            }
        }
        is Command.Report -> {
            val result = ledger.report(command.month, command.from, command.to, command.category)
            val scope = command.month ?: command.from?.let { "$it..${command.to}" } ?: "all time"
            println("Report for $scope")
            println("Expenses: ${result.count}")
            println("Total: ${result.total.display()}")
            if (result.byCategory.isNotEmpty()) {
                println("By category:")
                result.byCategory.forEach { (name, money) ->
                    println("  ${name.padEnd(18)} ${money.display()}")
                }
            }
        }
        is Command.AddCategory -> {
            val added = ledger.addCategory(command.name, command.parent)
            if (added) {
                println("Added category ${command.name.lowercase()}" +
                    (command.parent?.let { " under ${it.lowercase()}" } ?: ""))
            } else {
                println("Category ${command.name.lowercase()} already exists")
            }
        }
        is Command.Delete -> {
            val removed = ledger.deleteExpense(command.id)
            println("Deleted expense ${removed.id} (${removed.date}, ${removed.amount.display()})")
        }
        Command.ListCategories -> {
            ledger.categories().forEach { println(it) }
        }
        Command.Help -> printHelp()
    }
}

private fun printHelp() {
    println(
        """
        Expense Tracker - a Kotlin command-line application.

        Usage:
          add --amount 12.34 --category groceries --description "weekly shop" [--date 2026-11-28]
          list [--month 2026-11] [--category food]
          report [--month 2026-11 | --from 2026-01 --to 2026-03] [--category food]
          delete --id <id-or-unique-prefix>
          category --name <name> [--parent <parent>]
          categories
          help

        'list' shows the first 8 characters of each expense id; 'delete'
        accepts any unique prefix of an id.
        Data is stored under ./data (override with EXPENSE_DATA_DIR).
        """.trimIndent()
    )
}
