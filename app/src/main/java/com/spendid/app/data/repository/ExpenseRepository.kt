package com.spendid.app.data.repository

import android.content.ContentValues
import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Expense
import com.spendid.app.data.sync.FirebaseSyncManager
import com.spendid.app.util.ReceiptImageStore

class ExpenseRepository(
    private val dbHelper: DatabaseHelper,
    private val context: Context? = null
) {

    private val sync by lazy { context?.let { FirebaseSyncManager(it) } }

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
            put(DatabaseHelper.COL_AMOUNT, amount)
            put(DatabaseHelper.COL_DESCRIPTION, description)
            put(DatabaseHelper.COL_EXPENSE_CATEGORY_ID, categoryId)
            put(DatabaseHelper.COL_DATE, date)
            put(DatabaseHelper.COL_START_TIME, time)
            put(DatabaseHelper.COL_END_TIME, time)
            put(DatabaseHelper.COL_IMAGE_URI, imageUri)
        }

        val result = db.insert(DatabaseHelper.TABLE_EXPENSES, null, values)

        // Push to Firebase after successful local save
        if (result > 0) {
            val expense = Expense(
                id = result.toInt(),
                amount = amount,
                description = description,
                categoryId = categoryId,
                date = date,
                time = time,
                imageUri = imageUri
            )
            sync?.pushExpense(expense)
        }

        return result
    }

    fun getAllExpenses(): List<Expense> {
        val list = mutableListOf<Expense>()
        val db = dbHelper.readableDatabase

        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_EXPENSES} ORDER BY ${DatabaseHelper.COL_EXPENSE_ID} DESC",
            null
        )

        while (cursor.moveToNext()) {
            val expense = Expense(
                id = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_EXPENSE_ID)
                ),
                amount = cursor.getDouble(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_AMOUNT)
                ),
                description = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DESCRIPTION)
                ),
                categoryId = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_EXPENSE_CATEGORY_ID)
                ),
                date = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DATE)
                ),
                time = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_START_TIME)
                ),
                imageUri = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_IMAGE_URI)
                )
            )
            list.add(expense)
        }

        cursor.close()
        return list
    }

    /**
     * NEW: Get only recent expenses (efficient for HomeFragment)
     * Prevents loading all 10,000+ expenses just to show 5.
     */
    fun getRecentExpenses(limit: Int): List<Expense> {
        val list = mutableListOf<Expense>()
        val db = dbHelper.readableDatabase

        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_EXPENSES} ORDER BY ${DatabaseHelper.COL_EXPENSE_ID} DESC LIMIT ?",
            arrayOf(limit.toString())
        )

        while (cursor.moveToNext()) {
            val expense = Expense(
                id = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_EXPENSE_ID)
                ),
                amount = cursor.getDouble(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_AMOUNT)
                ),
                description = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DESCRIPTION)
                ),
                categoryId = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_EXPENSE_CATEGORY_ID)
                ),
                date = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DATE)
                ),
                time = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_START_TIME)
                ),
                imageUri = cursor.getString(
                    cursor.getColumnIndexOrThrow(DatabaseHelper.COL_IMAGE_URI)
                )
            )
            list.add(expense)
        }

        cursor.close()
        return list
    }

    fun deleteExpense(id: Int): Int {
        val db = dbHelper.writableDatabase

        // First, get the expense to retrieve imageUri for cleanup
        val expense = getExpenseById(id)

        val result = db.delete(
            DatabaseHelper.TABLE_EXPENSES,
            "${DatabaseHelper.COL_EXPENSE_ID} = ?",
            arrayOf(id.toString())
        )

        // FIXED: Delete the receipt image file if it exists (prevent orphaned files)
        if (result > 0) {
            expense?.imageUri?.let { ReceiptImageStore.deleteImage(it) }
            sync?.deleteExpense(id)
        }

        return result
    }

    fun getExpenseById(id: Int): Expense? {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_EXPENSES} WHERE ${DatabaseHelper.COL_EXPENSE_ID} = ?",
            arrayOf(id.toString())
        )

        return cursor.use {
            if (it.moveToFirst()) {
                Expense(
                    id = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.COL_EXPENSE_ID)),
                    amount = it.getDouble(it.getColumnIndexOrThrow(DatabaseHelper.COL_AMOUNT)),
                    description = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.COL_DESCRIPTION)),
                    categoryId = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.COL_EXPENSE_CATEGORY_ID)),
                    date = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.COL_DATE)),
                    time = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.COL_START_TIME)),
                    imageUri = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.COL_IMAGE_URI))
                )
            } else null
        }
    }

    fun getTotalExpensesForMonth(month: Int, year: Int): Double {
        val db = dbHelper.readableDatabase

        val startDate = String.format("%04d-%02d-01", year, month + 1)
        val endDate   = String.format("%04d-%02d-31", year, month + 1)

        val cursor = db.rawQuery(
            "SELECT SUM(${DatabaseHelper.COL_AMOUNT}) as total " +
                    "FROM ${DatabaseHelper.TABLE_EXPENSES} " +
                    "WHERE ${DatabaseHelper.COL_DATE} BETWEEN ? AND ?",
            arrayOf(startDate, endDate)
        )

        val total = if (cursor.moveToFirst()) cursor.getDouble(0) else 0.0
        cursor.close()
        return total
    }

    fun getDaysUnderBudget(): Int {
        val db = dbHelper.readableDatabase
        val calendar = java.util.Calendar.getInstance()
        val currentMonth = calendar.get(java.util.Calendar.MONTH)
        val currentYear  = calendar.get(java.util.Calendar.YEAR)

        // Need context for BudgetRepository — fall back gracefully if absent
        val budgetRepo = BudgetRepository(dbHelper, context)
        val budget = budgetRepo.getBudget(currentMonth, currentYear) ?: return 0

        val daysInMonth  = calendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val dailyBudget  = if (daysInMonth > 0) budget.amount / daysInMonth else budget.amount

        val startDate = String.format("%04d-%02d-01", currentYear, currentMonth + 1)
        val endDate   = String.format(
            "%04d-%02d-%02d", currentYear, currentMonth + 1,
            calendar.get(java.util.Calendar.DAY_OF_MONTH)
        )

        val cursor = db.rawQuery(
            """
            SELECT ${DatabaseHelper.COL_DATE}, SUM(${DatabaseHelper.COL_AMOUNT}) as daily_total
            FROM ${DatabaseHelper.TABLE_EXPENSES}
            WHERE ${DatabaseHelper.COL_DATE} BETWEEN ? AND ?
            GROUP BY ${DatabaseHelper.COL_DATE}
            HAVING daily_total <= ?
            """.trimIndent(),
            arrayOf(startDate, endDate, dailyBudget.toString())
        )

        var daysUnder = 0
        while (cursor.moveToNext()) daysUnder++
        cursor.close()
        return daysUnder
    }

    /**
     * NEW: Get all referenced receipt paths for orphan cleanup
     */
    fun getAllReceiptPaths(): Set<String> {
        val db = dbHelper.readableDatabase
        val paths = mutableSetOf<String>()

        val cursor = db.rawQuery(
            "SELECT ${DatabaseHelper.COL_IMAGE_URI} FROM ${DatabaseHelper.TABLE_EXPENSES} WHERE ${DatabaseHelper.COL_IMAGE_URI} IS NOT NULL",
            null
        )

        cursor.use {
            while (it.moveToNext()) {
                it.getString(0)?.let { path ->
                    if (path.startsWith("/")) {
                        paths.add(path)
                    }
                }
            }
        }

        return paths
    }
}