package com.nuiust.setu.expenses.storage

import com.nuiust.setu.expenses.structure.CategoryTree
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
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

    @Test
    fun `round trips names containing delimiters and newlines`() {
        // Regression: names with '|' used to be silently split into name+parent
        // on load, corrupting the hierarchy. FieldCodec now escapes them.
        val file = tempDir.resolve("escaped.txt")
        val original = CategoryTree()
        original.add("home|garden")
        original.add("tools\\shed", "home|garden")
        original.add("two\nlines", "home|garden")
        val store = CategoryStore(file)
        store.save(original)
        val loaded = store.load()
        assertTrue(loaded.contains("home|garden"))
        assertEquals("home|garden", loaded.parentOf("tools\\shed"))
        assertEquals("home|garden", loaded.parentOf("two\nlines"))
        assertEquals(2, loaded.childrenOf("home|garden").size)
    }

    @Test
    fun `rejects a record with too many unescaped fields`() {
        val file = tempDir.resolve("malformed.txt")
        Files.writeString(file, "a|b|c\n", StandardCharsets.UTF_8)
        assertThrows(IOException::class.java) {
            CategoryStore(file).load()
        }
    }

    @Test
    fun `rejects a parent cycle instead of silently breaking it`() {
        // Regression: a|b + b|a used to load with exit 0, silently promoting
        // one node to root and dropping the other parent link.
        val file = tempDir.resolve("cycle.txt")
        Files.writeString(file, "a|b\nb|a\n", StandardCharsets.UTF_8)
        val ex = assertThrows(IOException::class.java) { CategoryStore(file).load() }
        assertEquals(true, ex.message!!.contains("cycle"))
    }

    @Test
    fun `rejects a self parent`() {
        val file = tempDir.resolve("self.txt")
        Files.writeString(file, "a|a\n", StandardCharsets.UTF_8)
        assertThrows(IOException::class.java) { CategoryStore(file).load() }
    }

    @Test
    fun `rejects a parent reference to an unknown category`() {
        // Regression: snacks|no-such-parent used to load silently, making
        // snacks a root and losing the declared link without any warning.
        val file = tempDir.resolve("unknown-parent.txt")
        Files.writeString(file, "food\nsnacks|no-such-parent\n", StandardCharsets.UTF_8)
        val ex = assertThrows(IOException::class.java) { CategoryStore(file).load() }
        assertEquals(true, ex.message!!.contains("no-such-parent"))
    }

    @Test
    fun `rejects duplicate category records`() {
        // Regression: duplicate names used to be last-wins via toMap(),
        // silently rewriting the hierarchy.
        val file = tempDir.resolve("duplicate.txt")
        Files.writeString(file, "food\nfood|other\nother\n", StandardCharsets.UTF_8)
        val ex = assertThrows(IOException::class.java) { CategoryStore(file).load() }
        assertEquals(true, ex.message!!.contains("Duplicate"))
    }
}
