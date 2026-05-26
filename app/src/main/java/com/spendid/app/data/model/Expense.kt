package com.spendid.app.data.model

data class Expense(
    val id: Int,
    val amount: Double,
    val description: String,
    val categoryId: Int,
    val date: String,
    val time: String,
    val imageUri: String?
)