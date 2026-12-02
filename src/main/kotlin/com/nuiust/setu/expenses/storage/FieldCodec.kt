package com.nuiust.setu.expenses.storage

import java.io.IOException

/**
 * Shared escaping for the pipe-delimited persistence format.
 *
 * Both [ExpenseStore] and [CategoryStore] persist records as pipe-delimited
 * lines, so both must escape delimiters inside field values. Keeping the
 * codec in one place guarantees the two stores cannot drift apart — a
 * format-ambiguity bug fixed in one store is fixed for the whole class.
 */
internal object FieldCodec {

    /** Escapes backslashes, pipes and newlines so a field stays one field. */
    fun escape(field: String): String =
        field.replace("\\", "\\\\").replace("|", "\\|").replace("\n", "\\n")

    /** Joins fields with unescaped pipes as delimiters. */
    fun join(fields: List<String>): String = fields.joinToString("|") { escape(it) }

    /** Splits on unescaped pipes and unescapes the field contents. */
    fun split(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in line) {
            when {
                escaped -> {
                    when (ch) {
                        'n' -> current.append('\n')
                        else -> current.append(ch)
                    }
                    escaped = false
                }
                ch == '\\' -> escaped = true
                ch == '|' -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (escaped) throw IOException("Dangling escape character at end of record")
        result.add(current.toString())
        return result
    }
}
