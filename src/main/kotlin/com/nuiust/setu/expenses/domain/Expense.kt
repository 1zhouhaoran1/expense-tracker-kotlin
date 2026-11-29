package com.nuiust.setu.expenses.domain

import java.time.LocalDate

/** A single recorded expense. */
data class Expense(
    val id: String,
    val date: LocalDate,
    val amount: Money,
    val category: String,
    val description: String
) {
    init {
        require(id.isNotBlank()) { "Expense id must not be blank" }
        require(category.isNotBlank()) { "Category must not be blank" }
        require(description.isNotBlank()) { "Description must not be blank" }
    }

    val yearMonth: String
        get() = date.toString().substring(0, 7)
}
