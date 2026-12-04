package com.nuiust.setu.expenses

import com.nuiust.setu.expenses.storage.DataLock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * In-process tests of the CLI entry point. [run] returns the exit code instead
 * of calling System.exit, so the error-boundary and lock wiring are assertable
 * without spawning a JVM.
 */
class MainTest {

    @TempDir
    lateinit var tempDir: Path

    private fun capture(block: () -> Int): Pair<Int, String> {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val oldOut = System.out
        val oldErr = System.err
        System.setOut(PrintStream(out, true, StandardCharsets.UTF_8))
        System.setErr(PrintStream(err, true, StandardCharsets.UTF_8))
        val code = try {
            block()
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
        return code to out.toString(StandardCharsets.UTF_8) + err.toString(StandardCharsets.UTF_8)
    }

    @Test
    fun `help exits zero without creating a data directory`() {
        val dir = tempDir.resolve("data")
        val (code, output) = capture { run(arrayOf("help"), dir) }
        assertEquals(0, code)
        assertTrue(output.contains("Usage:"))
        assertFalse(Files.exists(dir))
    }

    @Test
    fun `add then list round trips through the CLI entry point`() {
        val (addCode, addOut) = capture {
            run(
                arrayOf("add", "--amount", "12.34", "--category", "groceries",
                    "--description", "lunch", "--date", "2026-12-03"),
                tempDir
            )
        }
        assertEquals(0, addCode)
        assertTrue(addOut.contains("Added expense"))
        val (listCode, listOut) = capture { run(arrayOf("list"), tempDir) }
        assertEquals(0, listCode)
        assertTrue(listOut.contains("lunch"))
        assertTrue(listOut.contains("Total: 1 expense(s)"))
    }

    @Test
    fun `corrupt data file exits one with a single-line message`() {
        Files.writeString(tempDir.resolve("expenses.txt"), "1|2026-12-03|12.34|food\n")
        val (code, output) = capture { run(arrayOf("list"), tempDir) }
        assertEquals(1, code)
        assertTrue(output.contains("Data file error"))
        assertFalse(output.contains("\tat "))
    }

    @Test
    fun `unknown category filter exits two`() {
        val (code, output) = capture { run(arrayOf("list", "--category", "fod"), tempDir) }
        assertEquals(2, code)
        assertTrue(output.contains("Unknown category"))
    }

    @Test
    fun `a held lock makes a mutating command exit one with a busy message`() {
        DataLock(tempDir, waitMillis = 200).use {
            val (code, output) = capture {
                run(
                    arrayOf("add", "--amount", "1.00", "--category", "food", "--description", "x"),
                    tempDir,
                    lockWaitOverride = 200
                )
            }
            assertEquals(1, code)
            assertTrue(output.contains("busy"))
        }
    }
}
