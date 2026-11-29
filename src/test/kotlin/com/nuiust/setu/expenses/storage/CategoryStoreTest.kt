package com.nuiust.setu.expenses.storage

import com.nuiust.setu.expenses.structure.CategoryTree
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

class CategoryStoreTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `loads hierarchy even when children appear before parents`() {
        // save() writes names alphabetically, so "dining|food" precedes "food".
        val file = tempDir.resolve("categories.txt")
        Files.writeString(
            file,
            "dining|food\nentertainment\nfood\ngroceries|food\n",
            StandardCharsets.UTF_8
        )
        val tree = CategoryStore(file).load()

        assertEquals("food", tree.parentOf("dining"))
        assertEquals("food", tree.parentOf("groceries"))
        assertEquals(2, tree.childrenOf("food").size)
        assertEquals(listOf("dining", "food", "groceries"), tree.withDescendants("food").sorted())
    }

    @Test
    fun `installs and persists default categories on first load`() {
        val file = tempDir.resolve("new-categories.txt")
        val tree = CategoryStore(file).load()
        assertTrue(tree.contains("food"))
        assertEquals("food", tree.parentOf("groceries"))
        assertTrue(Files.exists(file))
    }

    @Test
    fun `round trips a custom hierarchy`() {
        val file = tempDir.resolve("roundtrip.txt")
        val original = CategoryTree()
        original.add("pets")
        original.add("dogs", "pets")
        original.add("cats", "pets")
        val store = CategoryStore(file)
        store.save(original)
        val loaded = store.load()
        assertEquals("pets", loaded.parentOf("dogs"))
        assertEquals(2, loaded.childrenOf("pets").size)
    }
}
