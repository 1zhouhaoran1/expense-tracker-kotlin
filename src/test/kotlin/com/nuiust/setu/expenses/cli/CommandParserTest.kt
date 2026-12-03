package com.nuiust.setu.expenses.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CommandParserTest {

    private val parser = CommandParser()

    @Test
    fun `parses add command with all options`() {
        val command = parser.parse(arrayOf(
            "add", "--amount", "12.34", "--category", "groceries",
            "--description", "weekly shop", "--date", "2026-11-28"
        ))
        val add = assertInstanceOf(Command.Add::class.java, command)
        assertEquals("12.34", add.amount)
        assertEquals("groceries", add.category)
        assertEquals("weekly shop", add.description)
        assertEquals("2026-11-28", add.date)
    }

    @Test
    fun `parses report with a date range`() {
        val command = parser.parse(arrayOf(
            "report", "--from", "2026-01", "--to", "2026-03", "--category", "food"
        ))
        val report = assertInstanceOf(Command.Report::class.java, command)
        assertEquals("2026-01", report.from)
        assertEquals("2026-03", report.to)
        assertEquals("food", report.category)
    }

    @Test
    fun `rejects missing required option`() {
        val ex = assertThrows(CliException::class.java) {
            parser.parse(arrayOf("add", "--amount", "10"))
        }
        assertEquals(true, ex.message!!.contains("--category"))
    }

    @Test
    fun `rejects unknown option`() {
        val ex = assertThrows(CliException::class.java) {
            parser.parse(arrayOf("list", "--bogus", "value"))
        }
        assertEquals(true, ex.message!!.contains("--bogus"))
    }

    @Test
    fun `rejects repeated option`() {
        assertThrows(CliException::class.java) {
            parser.parse(arrayOf("list", "--month", "2026-01", "--month", "2026-02"))
        }
    }

    @Test
    fun `rejects option without value`() {
        assertThrows(CliException::class.java) {
            parser.parse(arrayOf("add", "--amount"))
        }
    }

    @Test
    fun `rejects invalid month format`() {
        assertThrows(CliException::class.java) {
            parser.parse(arrayOf("report", "--month", "2026-13"))
        }
    }

    @Test
    fun `rejects invalid date format`() {
        assertThrows(CliException::class.java) {
            parser.parse(arrayOf("add", "--amount", "1", "--category", "food",
                "--description", "x", "--date", "28/11/2026"))
        }
    }

    @Test
    fun `rejects combining month with range`() {
        assertThrows(CliException::class.java) {
            parser.parse(arrayOf("report", "--month", "2026-01", "--from", "2026-01", "--to", "2026-02"))
        }
    }

    @Test
    fun `rejects reversed range`() {
        assertThrows(CliException::class.java) {
            parser.parse(arrayOf("report", "--from", "2026-05", "--to", "2026-01"))
        }
    }

    @Test
    fun `parses help and categories commands`() {
        assertInstanceOf(Command.Help::class.java, parser.parse(arrayOf("help")))
        assertInstanceOf(Command.ListCategories::class.java, parser.parse(arrayOf("categories")))
    }

    @Test
    fun `parses delete command`() {
        val command = parser.parse(arrayOf("delete", "--id", "abc12345"))
        assertEquals("abc12345", assertInstanceOf(Command.Delete::class.java, command).id)
    }

    @Test
    fun `delete requires an id`() {
        assertThrows(CliException::class.java) { parser.parse(arrayOf("delete")) }
    }

    @Test
    fun `rejects unknown command`() {
        assertThrows(CliException::class.java) { parser.parse(arrayOf("frobnicate")) }
    }

    @Test
    fun `rejects empty invocation`() {
        assertThrows(CliException::class.java) { parser.parse(emptyArray()) }
    }
}
