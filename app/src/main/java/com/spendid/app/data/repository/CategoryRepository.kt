package com.spendid.app.data.repository

import android.content.ContentValues
import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Category
import com.spendid.app.data.sync.FirebaseSyncManager

class CategoryRepository(
    private val dbHelper: DatabaseHelper,
    private val context: Context? = null
) {

    private val sync by lazy { context?.let { FirebaseSyncManager(it) } }

    fun getAllCategories(): List<Category> {
        val categories = mutableListOf<Category>()
        val db = dbHelper.readableDatabase

        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_CATEGORIES} " +
                    "ORDER BY ${DatabaseHelper.COL_CATEGORY_NAME}",
            null
        )

        while (cursor.moveToNext()) {
            categories.add(
                Category(
                    categoryId = cursor.getInt(
                        cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CATEGORY_ID)
                    ),
                    name = cursor.getString(
                        cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CATEGORY_NAME)
                    ),
                    icon = cursor.getString(
                        cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CATEGORY_ICON)
                    )
                )
            )
        }
        cursor.close()
        return categories
    }

    fun insertCategory(name: String, icon: String = "📦"): Long {
        val db = dbHelper.writableDatabase

        // Check if already exists
        val check = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_CATEGORIES} " +
                    "WHERE ${DatabaseHelper.COL_CATEGORY_NAME} = ?",
            arrayOf(name)
        )
        if (check.moveToFirst()) {
            check.close()
            return -1L // already exists — no duplicate
        }
        check.close()

        val values = ContentValues().apply {
            put(DatabaseHelper.COL_CATEGORY_NAME, name)
            put(DatabaseHelper.COL_CATEGORY_ICON, icon)
        }

        val result = db.insert(DatabaseHelper.TABLE_CATEGORIES, null, values)

        // Push to Firebase after successful local insert
        if (result > 0) {
            val category = Category(
                categoryId = result.toInt(),
                name = name,
                icon = icon
            )
            sync?.pushCategory(category)
        }

        return result
    }

    fun deleteCategory(categoryId: Int): Int {
        val db = dbHelper.writableDatabase

        // Block delete if category is in use by any expense
        val check = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_EXPENSES} " +
                    "WHERE ${DatabaseHelper.COL_EXPENSE_CATEGORY_ID} = ?",
            arrayOf(categoryId.toString())
        )
        val isUsed = check.moveToFirst()
        check.close()

        if (isUsed) return -2 // in use — refuse delete

        return db.delete(
            DatabaseHelper.TABLE_CATEGORIES,
            "${DatabaseHelper.COL_CATEGORY_ID} = ?",
            arrayOf(categoryId.toString())
        )
        // Note: no Firebase delete for categories — user-created ones stay in
        // Firebase for restore on new devices. Default categories are seeded
        // locally and never pushed.
    }

    fun getCategoryById(categoryId: Int): Category? {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_CATEGORIES} " +
                    "WHERE ${DatabaseHelper.COL_CATEGORY_ID} = ?",
            arrayOf(categoryId.toString())
        )

        return cursor.use {
            if (it.moveToFirst()) {
                Category(
                    categoryId = it.getInt(
                        it.getColumnIndexOrThrow(DatabaseHelper.COL_CATEGORY_ID)
                    ),
                    name = it.getString(
                        it.getColumnIndexOrThrow(DatabaseHelper.COL_CATEGORY_NAME)
                    ),
                    icon = it.getString(
                        it.getColumnIndexOrThrow(DatabaseHelper.COL_CATEGORY_ICON)
                    )
                )
            } else null
        }
    }

    fun getCategoryNameById(categoryId: Int): String =
        getCategoryById(categoryId)?.name ?: "Unknown"
}