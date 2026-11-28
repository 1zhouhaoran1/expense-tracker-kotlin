package com.nuiust.setu.expenses.storage

import com.nuiust.setu.expenses.domain.Expense
import com.nuiust.setu.expenses.domain.Money
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/**
 * Persistence layer.
 *
 * Stores one expense per line using a small, explicit pipe-delimited format
 * (`id|date|amount(decimal)|category|description`). Delimiters inside fields
 * are escaped so the format stays unambiguous. Writes are atomic: data is
 * written to a temporary file in the same directory and then moved into
 * place, so a crash cannot leave a half-written store.
 */
class ExpenseStore(private val path: Path) {

    fun load(): List<Expense> {
        if (!Files.exists(path)) return emptyList()
        val lines = Files.readAllLines(path, StandardCharsets.UTF_8)
        return lines.mapIndexed { index, line ->
            parseLine(line, index + 1)
        }
    }

    fun save(expenses: List<Expense>) {
        val parent = path.toAbsolutePath().parent
            ?: throw IOException("Cannot determine parent directory of $path")
        Files.createDirectories(parent)
        val temp = Files.createTempFile(parent, "expenses-", ".tmp")
        try {
            val content = expenses.joinToString("\n") { serialize(it) }
            Files.writeString(temp, if (content.isEmpty()) "" else "$content\n", StandardCharsets.UTF_8)
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private fun serialize(expense: Expense): String = listOf(
        expense.id,
        expense.date.toString(),
        expense.amount.toDecimalString(),
        expense.category,
        expense.description
    ).joinToString("|") { field ->
        field.replace("\\", "\\\\").replace("|", "\\|").replace("\n", "\\n")
    }

    @Suppress("ThrowsCount") // each malformed-record case gets a specific message
    private fun parseLine(line: String, lineNumber: Int): Expense {
        if (line.isBlank()) throw IOException("Blank line at line $lineNumber is not allowed")
        val fields = split(line)
        if (fields.size != 5) {
            throw IOException("Malformed record at line $lineNumber: expected 5 fields, got ${fields.size}")
        }
        return runCatching {
            Expense(
                id = fields[0],
                date = LocalDate.parse(fields[1]),
                amount = Money.parse(fields[2]),
                category = fields[3],
                description = fields[4]
            )
        }.getOrElse { throw IOException("Invalid record at line $lineNumber: ${it.message}", it) }
    }

    /** Splits on unescaped pipes and unescapes the field contents. */
    private fun split(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in line) {
            when {
                escaped -> {
                    when (ch) {
                        'n' -> current.append('\n')
                        else -> current.append(ch)
                    }
                    escaped = false
                }
                ch == '\\' -> escaped = true
                ch == '|' -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (escaped) throw IOException("Dangling escape character at end of record")
        result.add(current.toString())
        return result
    }
}
