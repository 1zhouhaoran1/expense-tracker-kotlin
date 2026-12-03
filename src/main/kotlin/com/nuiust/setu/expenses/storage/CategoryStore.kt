package com.nuiust.setu.expenses.storage

import com.nuiust.setu.expenses.structure.CategoryTree
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Persists the category hierarchy as `name|parent` lines, with delimiters
 * inside names escaped by [FieldCodec] exactly as in [ExpenseStore].
 *
 * Uses the same atomic-write strategy as [ExpenseStore] so a crash cannot
 * corrupt the hierarchy. [load] validates the whole file before building the
 * tree: duplicate records, references to unknown parents and parent cycles
 * are rejected with line-oriented messages instead of being silently
 * reinterpreted. Construction is independent of line order: parents are
 * inserted before their children, which matters because save() writes names
 * alphabetically.
 */
class CategoryStore(private val path: Path) {

    /** Loads the hierarchy, or installs and persists a sensible default set. */
    fun load(): CategoryTree {
        if (!Files.exists(path)) {
            val tree = CategoryTree()
            DEFAULT_CATEGORIES.forEach { (name, parent) -> tree.add(name, parent) }
            save(tree)
            return tree
        }

        val parentByName = readRecords()
        validateReferences(parentByName)
        val tree = CategoryTree()
        parentByName.keys.sorted().forEach { name -> insertWithParents(tree, name, parentByName) }
        return tree
    }

    /** Parses records, normalising names exactly as [CategoryTree] does. */
    @Suppress("ThrowsCount") // each corrupt-record case gets a specific message
    private fun readRecords(): Map<String, String?> {
        val records = mutableMapOf<String, String?>()
        Files.readAllLines(path, StandardCharsets.UTF_8).forEachIndexed { index, line ->
            if (line.isBlank()) return@forEachIndexed
            val parts = FieldCodec.split(line)
            if (parts.size > 2 || parts[0].isBlank()) {
                throw IOException("Malformed category record at line ${index + 1}")
            }
            val name = parts[0].trim().lowercase()
            val parent = parts.getOrNull(1)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (name in records) {
                throw IOException("Duplicate category record for '$name' at line ${index + 1}")
            }
            records[name] = parent
        }
        return records
    }

    /** Rejects unknown parent references and cycles (including self-parents). */
    private fun validateReferences(records: Map<String, String?>) {
        records.forEach { (name, parent) ->
            if (parent != null && parent !in records) {
                throw IOException("Category '$name' references unknown parent '$parent'")
            }
        }
        records.keys.forEach { start ->
            val seen = mutableSetOf<String>()
            var current: String? = start
            while (current != null) {
                if (!seen.add(current)) {
                    throw IOException("Category parent cycle detected involving '$current'")
                }
                current = records[current]
            }
        }
    }

    /** Inserts a category after its whole ancestor chain (validated acyclic). */
    private fun insertWithParents(tree: CategoryTree, name: String, parents: Map<String, String?>) {
        if (tree.contains(name)) return
        parents[name]?.let { insertWithParents(tree, it, parents) }
        tree.add(name, parents[name])
    }

    fun save(tree: CategoryTree) {
        val parent = path.toAbsolutePath().parent
            ?: throw IOException("Cannot determine parent directory of $path")
        Files.createDirectories(parent)
        val temp = Files.createTempFile(parent, "categories-", ".tmp")
        try {
            val lines = tree.all().mapNotNull { name ->
                val parentName = tree.parentOf(name)
                if (parentName == null) FieldCodec.escape(name) else FieldCodec.join(listOf(name, parentName))
            }
            Files.writeString(
                temp,
                if (lines.isEmpty()) "" else lines.joinToString("\n") + "\n",
                StandardCharsets.UTF_8
            )
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private companion object {
        val DEFAULT_CATEGORIES = listOf(
            "food" to null,
            "groceries" to "food",
            "dining" to "food",
            "transport" to null,
            "housing" to null,
            "utilities" to null,
            "entertainment" to null,
            "health" to null,
            "other" to null
        )
    }
}
