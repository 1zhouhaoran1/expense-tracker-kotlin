package com.nuiust.setu.expenses

import com.nuiust.setu.expenses.storage.CategoryStore
import com.nuiust.setu.expenses.storage.DataLock
import com.nuiust.setu.expenses.storage.ExpenseStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Cross-process regression tests: real JVMs run the real CLI against one
 * shared data directory. Before the directory lock existed, parallel adds
 * silently lost writes (8 processes, all exit 0, only 2 expenses persisted).
 */
class ConcurrentCliTest {

    @TempDir
    lateinit var tempDir: Path

    private fun cli(args: List<String>, lockWaitMs: String? = null): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", "java")
        val command = listOf(
            java.toString(), "-cp", System.getProperty("java.class.path"),
            "com.nuiust.setu.expenses.MainKt"
        ) + args
        val builder = ProcessBuilder(command)
        builder.environment()["EXPENSE_DATA_DIR"] = tempDir.toString()
        lockWaitMs?.let { builder.environment()["EXPENSE_LOCK_WAIT_MS"] = it }
        builder.redirectErrorStream(true)
        return builder.start()
    }

    private fun await(process: Process): Pair<Int, String> {
        assertTrue(process.waitFor(90, TimeUnit.SECONDS), "CLI process timed out")
        return process.exitValue() to process.inputStream.readBytes().toString(Charsets.UTF_8)
    }

    @Test
    @Timeout(180)
    fun `parallel adds from separate processes are all preserved`() {
        val n = 6
        val processes = (1..n).map { i ->
            cli(listOf("add", "--amount", "1.0$i", "--category", "cat$i",
                "--description", "parallel-$i", "--date", "2026-12-03"))
        }
        processes.forEach { process ->
            val (code, output) = await(process)
            assertEquals(0, code, output)
        }
        val expenses = ExpenseStore(tempDir.resolve("expenses.txt")).load()
        assertEquals(n, expenses.size)
        (1..n).forEach { i ->
            assertTrue(expenses.any { it.description == "parallel-$i" }, "parallel-$i was lost")
        }
        val tree = CategoryStore(tempDir.resolve("categories.txt")).load()
        (1..n).forEach { i -> assertTrue(tree.contains("cat$i"), "category cat$i was lost") }
    }

    @Test
    @Timeout(180)
    fun `concurrent readers and a writer all succeed`() {
        val (seedCode, seedOut) = await(
            cli(listOf("add", "--amount", "5.00", "--category", "food", "--description", "seed"))
        )
        assertEquals(0, seedCode, seedOut)
        val writer = cli(listOf("add", "--amount", "7.50", "--category", "transport",
            "--description", "concurrent-write"))
        val readers = (1..3).map { cli(listOf("list")) }
        val (writeCode, writeOut) = await(writer)
        assertEquals(0, writeCode, writeOut)
        readers.forEach { reader ->
            val (code, output) = await(reader)
            assertEquals(0, code, output)
        }
        assertEquals(2, ExpenseStore(tempDir.resolve("expenses.txt")).load().size)
    }

    @Test
    @Timeout(180)
    fun `a busy directory rejects a writer with exit one and recovers after release`() {
        DataLock(tempDir, waitMillis = 500).use {
            val blocked = cli(
                listOf("add", "--amount", "1.00", "--category", "food", "--description", "blocked"),
                lockWaitMs = "500"
            )
            val (code, output) = await(blocked)
            assertEquals(1, code)
            assertTrue(output.contains("busy"), output)
        }
        val (retryCode, retryOut) = await(
            cli(listOf("add", "--amount", "1.00", "--category", "food", "--description", "blocked"))
        )
        assertEquals(0, retryCode, retryOut)
        assertEquals(1, ExpenseStore(tempDir.resolve("expenses.txt")).load().size)
    }
}
