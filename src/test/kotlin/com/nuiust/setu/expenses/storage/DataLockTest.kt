package com.nuiust.setu.expenses.storage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.util.concurrent.TimeUnit

class DataLockTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `mutex blocks a second acquirer while held`() {
        // Regression: without a cross-process mutex, parallel CLI writes
        // silently overwrote each other (8 adds persisted only 2).
        DataLock(tempDir, waitMillis = 200).use {
            val ex = assertThrows(IOException::class.java) { DataLock(tempDir, waitMillis = 200) }
            assertTrue(ex.message!!.contains("busy"))
        }
    }

    @Test
    fun `close releases the mutex and removes the lock file`() {
        DataLock(tempDir, waitMillis = 200).use { }
        DataLock(tempDir, waitMillis = 200).use {
            assertTrue(Files.exists(tempDir.resolve(".lock")))
        }
        assertTrue(Files.notExists(tempDir.resolve(".lock")))
    }

    @Test
    fun `creates the data directory and lock file when missing`() {
        val dir = tempDir.resolve("nested/data")
        DataLock(dir, waitMillis = 200).use {
            assertTrue(Files.isDirectory(dir))
            assertTrue(Files.exists(dir.resolve(".lock")))
        }
    }

    @Test
    fun `reclaims a lock left behind by a dead process`() {
        val java = Path.of(System.getProperty("java.home"), "bin", "java")
        val dead = ProcessBuilder(java.toString(), "-version").start()
        assertTrue(dead.waitFor(30, TimeUnit.SECONDS))
        Files.writeString(tempDir.resolve(".lock"), "${dead.pid()} -1\n")
        DataLock(tempDir, waitMillis = 200).use {
            val owner = Files.readString(tempDir.resolve(".lock")).trim().split(" ")[0].toLong()
            assertEquals(ProcessHandle.current().pid(), owner)
        }
    }

    @Test
    fun `reclaims an unparseable lock once it ages out`() {
        val lock = tempDir.resolve(".lock")
        Files.writeString(lock, "garbage-without-pid\n")
        Files.setLastModifiedTime(lock, FileTime.from(Instant.now().minusSeconds(120)))
        DataLock(tempDir, waitMillis = 200).use {
            assertTrue(Files.readString(lock).startsWith(ProcessHandle.current().pid().toString()))
        }
    }
}
