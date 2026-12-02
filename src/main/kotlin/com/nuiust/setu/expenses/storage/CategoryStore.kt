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
 * corrupt the hierarchy. [load] returns a fresh tree whose construction is
 * independent of line order: parents are inserted before their children,
 * which matters because save() writes names alphabetically.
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

        val parentByName = Files.readAllLines(path, StandardCharsets.UTF_8)
            .mapIndexed { index, line ->
                if (line.isBlank()) return@mapIndexed null
                val parts = FieldCodec.split(line)
                if (parts.size > 2 || parts[0].isBlank()) {
                    throw IOException("Malformed category record at line ${index + 1}")
                }
                parts[0] to parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
            }
            .filterNotNull()
            .toMap()

        val tree = CategoryTree()
        parentByName.keys.sorted().forEach { name -> insertWithParents(tree, name, parentByName) }
        return tree
    }

    /** Inserts a category after ensuring its whole ancestor chain exists. */
    private fun insertWithParents(
        tree: CategoryTree,
        name: String,
        parents: Map<String, String?>,
        visiting: Set<String> = emptySet()
    ) {
        if (tree.contains(name) || name in visiting) return
        val parent = parents[name]?.takeIf { it != name && it in parents }
        if (parent != null) {
            insertWithParents(tree, parent, parents, visiting + name)
        }
        if (!tree.contains(name)) {
            val safeParent = parent?.takeIf { tree.contains(it) }
            tree.add(name, safeParent)
        }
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
