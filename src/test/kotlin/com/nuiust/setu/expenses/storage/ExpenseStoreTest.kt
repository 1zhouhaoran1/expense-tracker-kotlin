package com.nuiust.setu.expenses.storage

import com.nuiust.setu.expenses.domain.Expense
import com.nuiust.setu.expenses.domain.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Path
import java.time.LocalDate

class ExpenseStoreTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `round trips expenses including escaped delimiters`() {
        val store = ExpenseStore(tempDir.resolve("expenses.txt"))
        val expenses = listOf(
            Expense("1", LocalDate.of(2026, 11, 28), Money.parse("12.34"), "food", "lunch | with a \\ slash"),
            Expense("2", LocalDate.of(2026, 12, 1), Money.parse("0.05"), "transport", "bus")
        )
        store.save(expenses)
        assertEquals(expenses, store.load())
    }

    @Test
    fun `returns empty list when file does not exist`() {
        val store = ExpenseStore(tempDir.resolve("missing.txt"))
        assertEquals(emptyList<Expense>(), store.load())
    }

    @Test
    fun `rejects malformed records with line numbers`() {
        val file = tempDir.resolve("bad.txt")
        java.nio.file.Files.writeString(file, "1|2026-11-28|12.34|food\n")
        val store = ExpenseStore(file)
        val ex = assertThrows(IOException::class.java) { store.load() }
        assertEquals(true, ex.message!!.contains("line 1"))
    }

    @Test
    fun `rejects duplicate expense ids with line numbers`() {
        // Regression: duplicate ids used to load silently, double-counting
        // reports and making delete-by-full-id report a nonsensical
        // "ambiguous prefix" error.
        val file = tempDir.resolve("dup.txt")
        java.nio.file.Files.writeString(
            file,
            "dup-id|2026-01-01|10.00|food|first\ndup-id|2026-01-02|90.00|food|second\n"
        )
        val ex = assertThrows(IOException::class.java) { ExpenseStore(file).load() }
        assertEquals(true, ex.message!!.contains("line 2"))
    }
}
