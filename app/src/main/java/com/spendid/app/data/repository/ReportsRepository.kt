package com.spendid.app.data.repository

import com.spendid.app.data.database.DatabaseHelper
import java.text.SimpleDateFormat
import java.util.Locale

class ReportsRepository(private val dbHelper: DatabaseHelper) {

    data class CategorySpending(
        val category: String,
        val totalAmount: Double,
        val percentage: Double,
        val icon: String
    )

    // Get category icons mapping
    private fun getCategoryIcon(category: String): String = when (category.lowercase()) {
        "food" -> "🍔"
        "transport" -> "🚗"
        "health" -> "💊"
        "shopping" -> "🛒"
        "entertainment" -> "🎬"
        else -> "📦"
    }

    // Get spending by category for a date range
    fun getSpendingByCategory(startDate: String, endDate: String): List<CategorySpending> {
        val db = dbHelper.readableDatabase
        val results = mutableListOf<CategorySpending>()

        // Updated query to join with categories table
        val query = """
            SELECT 
                ${DatabaseHelper.Companion.TABLE_CATEGORIES}.${DatabaseHelper.Companion.COL_CATEGORY_NAME} as category_name,
                ${DatabaseHelper.Companion.TABLE_CATEGORIES}.${DatabaseHelper.Companion.COL_CATEGORY_ICON} as category_icon,
                SUM(${DatabaseHelper.Companion.TABLE_EXPENSES}.${DatabaseHelper.Companion.COL_AMOUNT}) as total_spent
            FROM ${DatabaseHelper.Companion.TABLE_EXPENSES}
            JOIN ${DatabaseHelper.Companion.TABLE_CATEGORIES} 
                ON ${DatabaseHelper.Companion.TABLE_EXPENSES}.${DatabaseHelper.Companion.COL_EXPENSE_CATEGORY_ID} = ${DatabaseHelper.Companion.TABLE_CATEGORIES}.${DatabaseHelper.Companion.COL_CATEGORY_ID}
            WHERE ${DatabaseHelper.Companion.TABLE_EXPENSES}.${DatabaseHelper.Companion.COL_DATE} BETWEEN ? AND ?
            GROUP BY ${DatabaseHelper.Companion.TABLE_CATEGORIES}.${DatabaseHelper.Companion.COL_CATEGORY_NAME}
            ORDER BY total_spent DESC
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(startDate, endDate))

        var grandTotal = 0.0
        val tempList = mutableListOf<Triple<String, String, Double>>()

        while (cursor.moveToNext()) {
            val categoryName = cursor.getString(cursor.getColumnIndexOrThrow("category_name"))
            val categoryIcon = cursor.getString(cursor.getColumnIndexOrThrow("category_icon"))
            val total = cursor.getDouble(cursor.getColumnIndexOrThrow("total_spent"))
            tempList.add(Triple(categoryName, categoryIcon, total))
            grandTotal += total
        }
        cursor.close()

        // Calculate percentages and create result objects
        tempList.forEach { (categoryName, categoryIcon, total) ->
            val percentage = if (grandTotal > 0) (total / grandTotal) * 100 else 0.0
            results.add(
                CategorySpending(
                    category = categoryName,
                    totalAmount = total,
                    percentage = percentage,
                    icon = categoryIcon
                )
            )
        }

        return results
    }

    // Get the total spending for a date range
    fun getTotalSpending(startDate: String, endDate: String): Double {
        val db = dbHelper.readableDatabase

        val query = """
            SELECT SUM(${DatabaseHelper.Companion.COL_AMOUNT}) as total
            FROM ${DatabaseHelper.Companion.TABLE_EXPENSES}
            WHERE ${DatabaseHelper.Companion.COL_DATE} BETWEEN ? AND ?
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(startDate, endDate))

        var total = 0.0
        if (cursor.moveToFirst()) {
            total = cursor.getDouble(cursor.getColumnIndexOrThrow("total"))
        }
        cursor.close()

        return total
    }

    // Get expense count for a date range
    fun getExpenseCount(startDate: String, endDate: String): Int {
        val db = dbHelper.readableDatabase

        val query = """
            SELECT COUNT(*) as count
            FROM ${DatabaseHelper.Companion.TABLE_EXPENSES}
            WHERE ${DatabaseHelper.Companion.COL_DATE} BETWEEN ? AND ?
        """.trimIndent()

        val cursor = db.rawQuery(query, arrayOf(startDate, endDate))

        var count = 0
        if (cursor.moveToFirst()) {
            count = cursor.getInt(cursor.getColumnIndexOrThrow("count"))
        }
        cursor.close()

        return count
    }

    // Get total spending per day average
    fun getAverageDailySpending(startDate: String, endDate: String): Double {
        val total = getTotalSpending(startDate, endDate)

        val format = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val start = format.parse(startDate)
        val end = format.parse(endDate)

        val days = if (start != null && end != null) {
            val diff = end.time - start.time
            (diff / (24 * 60 * 60 * 1000)).toInt() + 1
        } else {
            30
        }

        return if (days > 0) total / days else 0.0
    }

    // Get top categories (limited)
    fun getTopCategories(startDate: String, endDate: String, limit: Int = 3): List<CategorySpending> {
        return getSpendingByCategory(startDate, endDate).take(limit)
    }
}