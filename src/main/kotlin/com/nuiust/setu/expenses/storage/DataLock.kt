package com.nuiust.setu.expenses.storage

import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Directory-level mutex that serialises CLI processes sharing one data
 * directory, covering the whole load-modify-save cycle so parallel writes
 * cannot silently overwrite each other.
 *
 * Implementation note: java.nio FileChannel.lock was measured on this platform
 * (OpenJDK 21, Windows 11) and its exclusive locks did NOT exclude a second
 * process, so the mutex instead relies on the atomic CREATE_NEW semantics of
 * Files.createFile: creating `.lock` succeeds for exactly one process at a
 * time. The lock file records the owner's pid and process start time; a lock
 * whose owner is dead (or whose pid was reused) is reclaimed immediately, and
 * an unparseable lock is reclaimed once it ages past STALE_MILLIS, so a crash
 * cannot wedge the directory permanently.
 *
 * This is a coarse-grained mutex: read-only commands take it too, which also
 * keeps a reader's open file handle from colliding with a writer's atomic
 * move on Windows.
 */
class DataLock(
    dir: Path,
    waitMillis: Long = DEFAULT_WAIT_MILLIS
) : AutoCloseable {

    private val lockFile: Path = dir.resolve(LOCK_FILE_NAME)
    private var owned = false

    init {
        Files.createDirectories(dir)
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitMillis)
        while (!owned) {
            owned = tryCreate()
            if (!owned) {
                if (System.nanoTime() >= deadline) {
                    throw IOException(
                        "Data directory is busy: another expense-tracker process is using it. Try again shortly."
                    )
                }
                TimeUnit.MILLISECONDS.sleep(POLL_MILLIS)
            }
        }
    }

    private fun tryCreate(): Boolean {
        return try {
            Files.createFile(lockFile)
            val pid = ProcessHandle.current().pid()
            val start = ProcessHandle.current().info().startInstant().map { it.toEpochMilli() }.orElse(-1L)
            Files.writeString(lockFile, "$pid $start\n")
            true
        } catch (_: FileAlreadyExistsException) {
            reclaimIfStale()
            false
        }
    }

    /** Deletes a lock whose owner is gone; returns true if it removed one. */
    private fun reclaimIfStale(): Boolean {
        val content = runCatching { Files.readString(lockFile) }.getOrNull() ?: return false
        val parts = content.trim().split(" ")
        val pid = parts.getOrNull(0)?.toLongOrNull() ?: return reclaimByAge()
        val owner = ProcessHandle.of(pid).orElse(null) ?: return Files.deleteIfExists(lockFile)
        if (isPidReused(owner, parts.getOrNull(1)?.toLongOrNull())) return Files.deleteIfExists(lockFile)
        return false
    }

    /** True when the pid now belongs to a different process than the lock owner. */
    private fun isPidReused(owner: ProcessHandle, recordedStart: Long?): Boolean {
        if (recordedStart == null || recordedStart < 0) return false
        val actualStart = owner.info().startInstant().orElse(null) ?: return false
        return actualStart.toEpochMilli() != recordedStart
    }

    private fun reclaimByAge(): Boolean {
        val modified = runCatching { Files.getLastModifiedTime(lockFile).toMillis() }.getOrNull() ?: return false
        return if (modified + STALE_MILLIS <= System.currentTimeMillis()) Files.deleteIfExists(lockFile) else false
    }

    override fun close() {
        if (owned) {
            Files.deleteIfExists(lockFile)
            owned = false
        }
    }

    companion object {
        const val DEFAULT_WAIT_MILLIS = 10_000L
        private const val LOCK_FILE_NAME = ".lock"
        private const val POLL_MILLIS = 50L
        private const val STALE_MILLIS = 30_000L
    }
}
