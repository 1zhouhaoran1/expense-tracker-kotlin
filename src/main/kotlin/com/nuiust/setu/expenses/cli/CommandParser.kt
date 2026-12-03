package com.nuiust.setu.expenses.cli

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException

/** Parsed representation of a single command-line invocation. */
sealed class Command {
    data class Add(
        val amount: String,
        val category: String,
        val description: String,
        val date: String? = null
    ) : Command()

    data class ListExpenses(
        val month: String? = null,
        val category: String? = null
    ) : Command()

    data class Report(
        val month: String? = null,
        val from: String? = null,
        val to: String? = null,
        val category: String? = null
    ) : Command()

    data class AddCategory(val name: String, val parent: String? = null) : Command()
    data class Delete(val id: String) : Command()
    data object ListCategories : Command()
    data object Help : Command()
}

/** A user-facing error with an actionable message. */
class CliException(message: String) : Exception(message)

/**
 * Hand-written argument parser.
 *
 * Deliberately explicit: every subcommand declares the options it accepts,
 * unknown options are rejected, repeated options are rejected, and required
 * values are validated. This keeps error messages useful and makes the
 * parsing behaviour straightforward to test.
 */
class CommandParser {

    fun parse(args: Array<String>): Command {
        if (args.isEmpty()) throw CliException("Missing command. Run with 'help' to see usage.")
        val command = args[0].lowercase()
        val options = parseOptions(args.drop(1))
        return when (command) {
            "add" -> parseAdd(options)
            "list" -> parseList(options)
            "report" -> parseReport(options)
            "category" -> parseCategory(options)
            "delete" -> {
                ensureOnly(options, setOf("id"))
                Command.Delete(required(options, "id"))
            }
            "categories" -> {
                ensureOnly(options, emptySet())
                Command.ListCategories
            }
            "help", "--help", "-h" -> Command.Help
            else -> throw CliException("Unknown command: $command. Run with 'help' to see usage.")
        }
    }

    @Suppress("ThrowsCount") // distinct validation errors give actionable CLI messages
    private fun parseOptions(tokens: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            if (!token.startsWith("--")) {
                throw CliException("Unexpected argument: $token (options must start with --)")
            }
            val name = token.removePrefix("--")
            if (name.isEmpty()) throw CliException("Empty option name in $token")
            if (name in result) throw CliException("Option --$name was provided more than once")
            if (index + 1 >= tokens.size) throw CliException("Option --$name requires a value")
            val value = tokens[index + 1]
            if (value.startsWith("--")) throw CliException("Option --$name requires a value")
            result[name] = value
            index += 2
        }
        return result
    }

    private fun parseAdd(options: Map<String, String>): Command {
        ensureOnly(options, setOf("amount", "category", "description", "date"))
        val amount = required(options, "amount")
        val category = required(options, "category")
        val description = required(options, "description")
        options["date"]?.let { validateDate(it) }
        return Command.Add(amount, category, description, options["date"])
    }

    private fun parseList(options: Map<String, String>): Command {
        ensureOnly(options, setOf("month", "category"))
        options["month"]?.let { validateMonth(it) }
        return Command.ListExpenses(options["month"], options["category"])
    }

    @Suppress("ThrowsCount") // distinct validation errors give actionable CLI messages
    private fun parseReport(options: Map<String, String>): Command {
        ensureOnly(options, setOf("month", "from", "to", "category"))
        options["month"]?.let { validateMonth(it) }
        options["from"]?.let { validateMonth(it) }
        options["to"]?.let { validateMonth(it) }
        val month = options["month"]
        val from = options["from"]
        val to = options["to"]
        if (month != null && (from != null || to != null)) {
            throw CliException("--month cannot be combined with --from or --to")
        }
        if ((from == null) != (to == null)) {
            throw CliException("--from and --to must be provided together")
        }
        if (from != null && to != null) {
            val start = YearMonth.parse(from)
            val end = YearMonth.parse(to)
            if (start.isAfter(end)) throw CliException("--from must not be after --to")
        }
        return Command.Report(month, from, to, options["category"])
    }

    private fun parseCategory(options: Map<String, String>): Command {
        ensureOnly(options, setOf("name", "parent"))
        val name = required(options, "name")
        return Command.AddCategory(name, options["parent"])
    }

    private fun required(options: Map<String, String>, name: String): String {
        val value = options[name]?.trim()
        if (value.isNullOrEmpty()) throw CliException("Missing required option --$name")
        return value
    }

    private fun ensureOnly(options: Map<String, String>, allowed: Set<String>) {
        val unknown = options.keys - allowed
        if (unknown.isNotEmpty()) {
            throw CliException("Unknown option(s): ${unknown.sorted().joinToString(", ") { "--$it" }}")
        }
    }

    private fun validateDate(value: String) {
        try {
            LocalDate.parse(value)
        } catch (_: DateTimeParseException) {
            throw CliException("Invalid date '$value'; expected ISO format YYYY-MM-DD")
        }
    }

    private fun validateMonth(value: String) {
        try {
            YearMonth.parse(value)
        } catch (_: DateTimeParseException) {
            throw CliException("Invalid month '$value'; expected ISO format YYYY-MM")
        }
    }
}
