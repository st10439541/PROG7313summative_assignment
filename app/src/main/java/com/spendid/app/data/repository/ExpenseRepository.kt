package com.spendid.app.data.repository

import android.content.ContentValues
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Expense

class ExpenseRepository(private val dbHelper: DatabaseHelper) {

    fun insertExpense(
        amount: Double,
        description: String,
        categoryId: Int,
        date: String,
        time: String,
        imageUri: String?
    ): Long {
        val db = dbHelper.writableDatabase

        val values = ContentValues().apply {
            put(DatabaseHelper.Companion.COL_AMOUNT, amount)
            put(DatabaseHelper.Companion.COL_DESCRIPTION, description)
            put(DatabaseHelper.Companion.COL_EXPENSE_CATEGORY_ID, categoryId) // fixed constant name
            put(DatabaseHelper.Companion.COL_DATE, date)
            put(DatabaseHelper.Companion.COL_START_TIME, time)
            put(DatabaseHelper.Companion.COL_END_TIME, time)
            put(DatabaseHelper.Companion.COL_IMAGE_URI, imageUri)
        }

        return db.insert(DatabaseHelper.Companion.TABLE_EXPENSES, null, values)
    }

    fun getAllExpenses(): List<Expense> {
        val list = mutableListOf<Expense>()
        val db = dbHelper.readableDatabase

        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.Companion.TABLE_EXPENSES} ORDER BY ${DatabaseHelper.Companion.COL_EXPENSE_ID} DESC",
            null
        )

        while (cursor.moveToNext()) {
            val expense = Expense(
                id = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_EXPENSE_ID)
                ),
                amount = cursor.getDouble(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_AMOUNT)
                ),
                description = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_DESCRIPTION)
                ),
                categoryId = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_EXPENSE_CATEGORY_ID)
                ),
                date = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_DATE)
                ),
                time = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_START_TIME)
                ),
                imageUri = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_IMAGE_URI)
                )
            )

            list.add(expense)
        }

        cursor.close()
        return list
    }

    //delete functionality for removing expenses
    fun deleteExpense(id: Int): Int {
        val db = dbHelper.writableDatabase

        return db.delete(
            DatabaseHelper.Companion.TABLE_EXPENSES,
            "${DatabaseHelper.Companion.COL_EXPENSE_ID} = ?",
            arrayOf(id.toString())
        )
    }
    // Add these methods to your existing ExpenseRepository class

    fun getTotalExpensesForMonth(month: Int, year: Int): Double {
        val db = dbHelper.readableDatabase

        val startDate = String.format("%04d-%02d-01", year, month + 1)
        val endDate = String.format("%04d-%02d-31", year, month + 1)

        val cursor = db.rawQuery(
            "SELECT SUM(${DatabaseHelper.Companion.COL_AMOUNT}) as total FROM ${DatabaseHelper.Companion.TABLE_EXPENSES} WHERE ${DatabaseHelper.Companion.COL_DATE} BETWEEN ? AND ?",
            arrayOf(startDate, endDate)
        )

        val total = if (cursor.moveToFirst()) {
            cursor.getDouble(0)
        } else {
            0.0
        }
        cursor.close()
        return total
    }

    fun getDaysUnderBudget(): Int {
        val db = dbHelper.readableDatabase
        val calendar = java.util.Calendar.getInstance()
        val currentMonth = calendar.get(java.util.Calendar.MONTH)
        val currentYear = calendar.get(java.util.Calendar.YEAR)

        val budgetRepo = BudgetRepository(dbHelper)
        val budget = budgetRepo.getBudget(currentMonth, currentYear) ?: return 0

        val daysInMonth = calendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val dailyBudget = if (daysInMonth > 0) budget.amount / daysInMonth else budget.amount

        val startDate = String.format("%04d-%02d-01", currentYear, currentMonth + 1)
        val endDate = String.format("%04d-%02d-%02d", currentYear, currentMonth + 1,
            calendar.get(java.util.Calendar.DAY_OF_MONTH))

        val cursor = db.rawQuery(
            """
        SELECT ${DatabaseHelper.Companion.COL_DATE}, SUM(${DatabaseHelper.Companion.COL_AMOUNT}) as daily_total
        FROM ${DatabaseHelper.Companion.TABLE_EXPENSES}
        WHERE ${DatabaseHelper.Companion.COL_DATE} BETWEEN ? AND ?
        GROUP BY ${DatabaseHelper.Companion.COL_DATE}
        HAVING daily_total <= ?
        """.trimIndent(),
            arrayOf(startDate, endDate, dailyBudget.toString())
        )

        var daysUnder = 0
        while (cursor.moveToNext()) {
            daysUnder++
        }
        cursor.close()
        return daysUnder
    }
}