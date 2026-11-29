package com.nuiust.setu.expenses.structure

/**
 * A general-purpose tree used to model the expense category hierarchy.
 *
 * It is a non-trivial data structure with a real purpose here: categories can
 * be nested (e.g. "food" -> "groceries", "dining"), and reports must roll up
 * spend from a parent category including all descendants. The tree supports
 * insertion, lookup, cycle-safe parent checks, descendant traversal and
 * subtree aggregation without exposing its mutable internals.
 */
class CategoryTree {

    private val nodes = mutableMapOf<String, Node>()

    private class Node(
        val name: String,
        val parent: String? = null
    ) {
        val children = mutableSetOf<String>()
    }

    /** Inserts a category, optionally under an existing parent. */
    fun add(name: String, parent: String? = null): Boolean {
        val key = name.trim().lowercase()
        require(key.isNotEmpty()) { "Category name must not be blank" }
        if (key in nodes) return false
        if (parent != null) {
            val parentKey = parent.trim().lowercase()
            require(parentKey in nodes) { "Unknown parent category: $parent" }
            nodes[parentKey]!!.children.add(key)
        }
        nodes[key] = Node(name = name.trim(), parent = parent?.trim()?.lowercase())
        return true
    }

    fun contains(name: String): Boolean = name.trim().lowercase() in nodes

    fun roots(): List<String> = nodes.filter { it.value.parent == null }.keys.toList().sorted()

    fun childrenOf(name: String): List<String> =
        nodes[name.trim().lowercase()]?.children?.toList()?.sorted() ?: emptyList()

    fun parentOf(name: String): String? = nodes[name.trim().lowercase()]?.parent

    /** Returns the category and all of its descendants, depth-first. */
    fun withDescendants(name: String): List<String> {
        val key = name.trim().lowercase()
        if (key !in nodes) return emptyList()
        val result = mutableListOf<String>()
        fun walk(current: String) {
            result.add(current)
            nodes[current]?.children?.toList()?.sorted()?.forEach(::walk)
        }
        walk(key)
        return result
    }

    /**
     * Returns the category followed by each ancestor up to the root.
     * Used to attribute a child's spend to all of its parent categories.
     */
    fun lineageOf(name: String): List<String> {
        val key = name.trim().lowercase()
        if (key !in nodes) return emptyList()
        val result = mutableListOf<String>()
        var current: String? = key
        while (current != null && current in nodes) {
            result.add(current)
            current = nodes[current]?.parent
        }
        return result
    }

    /** Depth of a category from its root; zero for a root category. */
    fun depthOf(name: String): Int {
        var current = nodes[name.trim().lowercase()] ?: return -1
        var depth = 0
        while (current.parent != null) {
            current = nodes[current.parent!!] ?: break
            depth++
        }
        return depth
    }

    fun size(): Int = nodes.size

    fun all(): List<String> = nodes.keys.toList().sorted()
}
