package com.spendid.app.data.repository

import android.content.ContentValues
import com.spendid.app.util.PasswordHasher
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.UserEntity

class UserRepository(private val dbHelper: DatabaseHelper) {

    fun insertUser(username: String, password: String): Long {
        val db = dbHelper.writableDatabase
        return try {
            db.beginTransaction()

            val existsCursor = db.rawQuery(
                "SELECT id FROM ${DatabaseHelper.TABLE_USERS} WHERE ${DatabaseHelper.COL_USERNAME} = ?",
                arrayOf(username)
            )
            val exists = existsCursor.use { it.moveToFirst() }
            if (exists) {
                println("USERNAME EXISTS")
                return -1
            }

            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hash(password, salt)

            val values = ContentValues().apply {
                put(DatabaseHelper.COL_USERNAME, username)
                put(DatabaseHelper.COL_PASSWORD_HASH, hash)
                put(DatabaseHelper.COL_SALT, salt)
                put(DatabaseHelper.COL_TUTORIAL_COMPLETED, 0)
                put(DatabaseHelper.COL_DISPLAY_NAME, "")
            }

            val result = db.insert(DatabaseHelper.TABLE_USERS, null, values)
            db.setTransactionSuccessful()
            result
        } catch (e: Exception) {
            println("DB ERROR: ${e.message}")
            e.printStackTrace()
            -1
        } finally {
            try {
                db.endTransaction()
            } catch (e: IllegalStateException) { /* nothing to end */ }
        }
    }

    fun usernameExists(username: String): Int {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT COUNT(*) FROM ${DatabaseHelper.TABLE_USERS} WHERE ${DatabaseHelper.COL_USERNAME} = ?",
            arrayOf(username)
        )
        return cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    fun login(username: String, password: String): UserEntity? {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_USERS} WHERE ${DatabaseHelper.COL_USERNAME} = ?",
            arrayOf(username)
        )
        return cursor.use {
            if (!it.moveToFirst()) return null

            val storedHash = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.COL_PASSWORD_HASH))
            val salt = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.COL_SALT))
            if (!PasswordHasher.verify(password, salt, storedHash)) return null

            buildUser(it)
        }
    }

    fun getUserById(id: Int): UserEntity? {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM ${DatabaseHelper.TABLE_USERS} WHERE ${DatabaseHelper.COL_ID} = ?",
            arrayOf(id.toString())
        )
        return cursor.use { if (it.moveToFirst()) buildUser(it) else null }
    }

    /**
     * Build a UserEntity from a cursor positioned on a users row.
     *
     * Uses getColumnIndex (returns -1 if absent) rather than
     * getColumnIndexOrThrow so newer columns added in onUpgrade don't crash
     * older builds during the upgrade window.
     */
    private fun buildUser(c: android.database.Cursor): UserEntity {
        fun str(col: String): String {
            val idx = c.getColumnIndex(col)
            return if (idx >= 0) c.getString(idx) ?: "" else ""
        }
        fun int(col: String): Int {
            val idx = c.getColumnIndex(col)
            return if (idx >= 0) c.getInt(idx) else 0
        }

        return UserEntity(
            id = int(DatabaseHelper.COL_ID),
            username = str(DatabaseHelper.COL_USERNAME),
            passwordHash = str(DatabaseHelper.COL_PASSWORD_HASH),
            salt = str(DatabaseHelper.COL_SALT),
            displayName = str(DatabaseHelper.COL_DISPLAY_NAME),
            tutorialCompleted = int(DatabaseHelper.COL_TUTORIAL_COMPLETED) == 1,
            financialGoal = str(DatabaseHelper.COL_FINANCIAL_GOAL),
            spendingHabit = str(DatabaseHelper.COL_SPENDING_HABIT),
            budgetAlerts = int(DatabaseHelper.COL_BUDGET_ALERTS) == 1,
            dailyReminder = int(DatabaseHelper.COL_DAILY_REMINDER) == 1,
            badgeNotifications = int(DatabaseHelper.COL_BADGE_NOTIFICATIONS) == 1
        )
    }

    fun updateUser(user: UserEntity) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_TUTORIAL_COMPLETED, if (user.tutorialCompleted) 1 else 0)
        }
        db.update(
            DatabaseHelper.TABLE_USERS,
            values,
            "${DatabaseHelper.COL_ID} = ?",
            arrayOf(user.id.toString())
        )
    }

    /** Update just the user's friendly display name. */
    fun setDisplayName(userId: Int, displayName: String) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_DISPLAY_NAME, displayName)
        }
        db.update(
            DatabaseHelper.TABLE_USERS,
            values,
            "${DatabaseHelper.COL_ID} = ?",
            arrayOf(userId.toString())
        )
    }

    fun updateTutorialOptions(
        userId: Int,
        financialGoal: String,
        spendingHabit: String,
        budgetAlerts: Boolean,
        dailyReminder: Boolean,
        badgeNotifications: Boolean,
    ) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_FINANCIAL_GOAL, financialGoal)
            put(DatabaseHelper.COL_SPENDING_HABIT, spendingHabit)
            put(DatabaseHelper.COL_BUDGET_ALERTS, if (budgetAlerts) 1 else 0)
            put(DatabaseHelper.COL_DAILY_REMINDER, if (dailyReminder) 1 else 0)
            put(DatabaseHelper.COL_BADGE_NOTIFICATIONS, if (badgeNotifications) 1 else 0)
            put(DatabaseHelper.COL_TUTORIAL_COMPLETED, 1)
        }
        db.update(
            DatabaseHelper.TABLE_USERS,
            values,
            "${DatabaseHelper.COL_ID} = ?",
            arrayOf(userId.toString())
        )
    }

    fun updateUserWithTutorialOptions(
        userId: Int,
        tutorialCompleted: Boolean,
        financialGoal: String,
        spendingHabit: String,
        budgetAlerts: Boolean,
        dailyReminder: Boolean,
        badgeNotifications: Boolean,
    ) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_TUTORIAL_COMPLETED, if (tutorialCompleted) 1 else 0)
            put(DatabaseHelper.COL_FINANCIAL_GOAL, financialGoal)
            put(DatabaseHelper.COL_SPENDING_HABIT, spendingHabit)
            put(DatabaseHelper.COL_BUDGET_ALERTS, if (budgetAlerts) 1 else 0)
            put(DatabaseHelper.COL_DAILY_REMINDER, if (dailyReminder) 1 else 0)
            put(DatabaseHelper.COL_BADGE_NOTIFICATIONS, if (badgeNotifications) 1 else 0)
        }
        db.update(
            DatabaseHelper.TABLE_USERS,
            values,
            "${DatabaseHelper.COL_ID} = ?",
            arrayOf(userId.toString())
        )
    }
}