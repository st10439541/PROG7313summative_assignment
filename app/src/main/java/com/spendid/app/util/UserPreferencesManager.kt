// com/spendid/app/util/UserPreferencesManager.kt
package com.spendid.app.util

import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.UserRepository

class UserPreferencesManager(context: Context) {

    private val dbHelper = DatabaseHelper(context)
    private val userRepo = UserRepository(dbHelper)
    private val sharedPrefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_CURRENT_USER_ID = "current_user_id"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"

        const val GOAL_SAVE_MONEY = "Save more money"
        const val GOAL_TRACK_SPENDING = "Track my spending"
        const val GOAL_REACH_GOAL = "Reach a financial goal"
        const val GOAL_HOUSEHOLD = "Manage household budget"

        const val HABIT_DISCIPLINED = "Very disciplined"
        const val HABIT_IN_CONTROL = "Mostly in control"
        const val HABIT_NEEDS_IMPROVEMENT = "Needs improvement"
        const val HABIT_OVERSPEND = "Often overspend"
    }

    fun getCurrentUserId(): Int {
        return sharedPrefs.getInt(KEY_CURRENT_USER_ID, -1)
    }

    fun setCurrentUserId(userId: Int) {
        sharedPrefs.edit().putInt(KEY_CURRENT_USER_ID, userId).apply()
    }

    fun isLoggedIn(): Boolean {
        return sharedPrefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    fun setLoggedIn(loggedIn: Boolean) {
        sharedPrefs.edit().putBoolean(KEY_IS_LOGGED_IN, loggedIn).apply()
    }

    fun saveFinancialGoal(goal: String) {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT * FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            cursor.use {
                if (it.moveToFirst()) {
                    val spendingHabit = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_SPENDING_HABIT)) ?: ""
                    val budgetAlerts = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_BUDGET_ALERTS)) == 1
                    val dailyReminder = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_DAILY_REMINDER)) == 1
                    val badgeNotifications = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_BADGE_NOTIFICATIONS)) == 1

                    userRepo.updateTutorialOptions(
                        userId, goal, spendingHabit,
                        budgetAlerts, dailyReminder, badgeNotifications
                    )
                }
            }
        }
    }

    fun getFinancialGoal(): String {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT ${DatabaseHelper.Companion.COL_FINANCIAL_GOAL} FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            return cursor.use {
                if (it.moveToFirst()) {
                    val goal = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_FINANCIAL_GOAL))
                    goal?.takeIf { it.isNotEmpty() } ?: GOAL_SAVE_MONEY
                } else {
                    GOAL_SAVE_MONEY
                }
            }
        }
        return GOAL_SAVE_MONEY
    }

    fun saveSpendingHabit(habit: String) {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT * FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            cursor.use {
                if (it.moveToFirst()) {
                    val financialGoal = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_FINANCIAL_GOAL)) ?: ""
                    val budgetAlerts = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_BUDGET_ALERTS)) == 1
                    val dailyReminder = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_DAILY_REMINDER)) == 1
                    val badgeNotifications = it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_BADGE_NOTIFICATIONS)) == 1

                    userRepo.updateTutorialOptions(
                        userId, financialGoal, habit,
                        budgetAlerts, dailyReminder, badgeNotifications
                    )
                }
            }
        }
    }

    fun getSpendingHabit(): String {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT ${DatabaseHelper.Companion.COL_SPENDING_HABIT} FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            return cursor.use {
                if (it.moveToFirst()) {
                    val habit = it.getString(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_SPENDING_HABIT))
                    habit?.takeIf { it.isNotEmpty() } ?: HABIT_IN_CONTROL
                } else {
                    HABIT_IN_CONTROL
                }
            }
        }
        return HABIT_IN_CONTROL
    }

    fun areBudgetAlertsEnabled(): Boolean {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT ${DatabaseHelper.Companion.COL_BUDGET_ALERTS} FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            return cursor.use {
                if (it.moveToFirst()) {
                    it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_BUDGET_ALERTS)) == 1
                } else true
            }
        }
        return true
    }

    fun isDailyReminderEnabled(): Boolean {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT ${DatabaseHelper.Companion.COL_DAILY_REMINDER} FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            return cursor.use {
                if (it.moveToFirst()) {
                    it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_DAILY_REMINDER)) == 1
                } else false
            }
        }
        return false
    }

    fun areBadgeNotificationsEnabled(): Boolean {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT ${DatabaseHelper.Companion.COL_BADGE_NOTIFICATIONS} FROM ${DatabaseHelper.Companion.TABLE_USERS} WHERE ${DatabaseHelper.Companion.COL_ID} = ?",
                arrayOf(userId.toString())
            )

            return cursor.use {
                if (it.moveToFirst()) {
                    it.getInt(it.getColumnIndexOrThrow(DatabaseHelper.Companion.COL_BADGE_NOTIFICATIONS)) == 1
                } else false
            }
        }
        return false
    }

    fun setTutorialCompleted(completed: Boolean) {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val user = userRepo.getUserById(userId)
            if (user != null) {
                userRepo.updateUser(user.copy(tutorialCompleted = completed))
            }
        }
    }

    fun isTutorialCompleted(): Boolean {
        val userId = getCurrentUserId()
        if (userId != -1) {
            val user = userRepo.getUserById(userId)
            return user?.tutorialCompleted ?: false
        }
        return false
    }
}