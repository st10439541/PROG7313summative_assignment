// com/spendid/app/util/UserPreferencesManager.kt
package com.spendid.app.util

import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.UserRepository

class UserPreferencesManager(context: Context) {

    private val dbHelper = DatabaseHelper.getInstance(context)
    private val userRepo = UserRepository(dbHelper)
    private val sharedPrefs = context.applicationContext
        .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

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

        const val DEFAULT_DISPLAY_NAME = "User"
    }

    // ---------- Login state (SharedPreferences) ----------

    fun getCurrentUserId(): Int =
        sharedPrefs.getInt(KEY_CURRENT_USER_ID, -1)

    fun setCurrentUserId(userId: Int) {
        sharedPrefs.edit().putInt(KEY_CURRENT_USER_ID, userId).apply()
    }

    fun isLoggedIn(): Boolean =
        sharedPrefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun setLoggedIn(loggedIn: Boolean) {
        sharedPrefs.edit().putBoolean(KEY_IS_LOGGED_IN, loggedIn).apply()
    }

    // ---------- Display name (DB) ----------

    /**
     * Friendly name shown in greetings and on the profile screen.
     *
     * Returns, in order of preference:
     *  - the user's displayName from the DB, if non-empty
     *  - the user's login username, as a sensible fallback
     *  - DEFAULT_DISPLAY_NAME ("User") if no user is logged in
     */
    fun getDisplayName(): String {
        val userId = getCurrentUserId()
        if (userId == -1) return DEFAULT_DISPLAY_NAME
        val user = userRepo.getUserById(userId) ?: return DEFAULT_DISPLAY_NAME
        return user.displayName.takeIf { it.isNotEmpty() } ?: user.username
    }

    fun setDisplayName(displayName: String) {
        val userId = getCurrentUserId()
        if (userId == -1) return
        userRepo.setDisplayName(userId, displayName)
    }

    // ---------- DB-backed per-user settings ----------

    private data class UserSettings(
        val financialGoal: String,
        val spendingHabit: String,
        val budgetAlerts: Boolean,
        val dailyReminder: Boolean,
        val badgeNotifications: Boolean
    )

    private fun readSettings(): UserSettings? {
        val userId = getCurrentUserId()
        if (userId == -1) return null

        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT ${DatabaseHelper.COL_FINANCIAL_GOAL},
                   ${DatabaseHelper.COL_SPENDING_HABIT},
                   ${DatabaseHelper.COL_BUDGET_ALERTS},
                   ${DatabaseHelper.COL_DAILY_REMINDER},
                   ${DatabaseHelper.COL_BADGE_NOTIFICATIONS}
            FROM ${DatabaseHelper.TABLE_USERS}
            WHERE ${DatabaseHelper.COL_ID} = ?
            """.trimIndent(),
            arrayOf(userId.toString())
        )

        return cursor.use {
            if (it.moveToFirst()) {
                UserSettings(
                    financialGoal = it.getString(0) ?: "",
                    spendingHabit = it.getString(1) ?: "",
                    budgetAlerts = it.getInt(2) == 1,
                    dailyReminder = it.getInt(3) == 1,
                    badgeNotifications = it.getInt(4) == 1
                )
            } else null
        }
    }

    private fun writeAllSettings(s: UserSettings) {
        val userId = getCurrentUserId()
        if (userId == -1) return
        userRepo.updateTutorialOptions(
            userId = userId,
            financialGoal = s.financialGoal,
            spendingHabit = s.spendingHabit,
            budgetAlerts = s.budgetAlerts,
            dailyReminder = s.dailyReminder,
            badgeNotifications = s.badgeNotifications
        )
    }

    // ---------- Getters ----------

    fun getFinancialGoal(): String =
        readSettings()?.financialGoal?.takeIf { it.isNotEmpty() } ?: GOAL_SAVE_MONEY

    fun getSpendingHabit(): String =
        readSettings()?.spendingHabit?.takeIf { it.isNotEmpty() } ?: HABIT_IN_CONTROL

    fun areBudgetAlertsEnabled(): Boolean =
        readSettings()?.budgetAlerts ?: true

    fun isDailyReminderEnabled(): Boolean =
        readSettings()?.dailyReminder ?: false

    fun areBadgeNotificationsEnabled(): Boolean =
        readSettings()?.badgeNotifications ?: false

    // ---------- Setters ----------

    fun saveFinancialGoal(goal: String) {
        val current = readSettings() ?: return
        writeAllSettings(current.copy(financialGoal = goal))
    }

    fun saveSpendingHabit(habit: String) {
        val current = readSettings() ?: return
        writeAllSettings(current.copy(spendingHabit = habit))
    }

    fun setBudgetAlertsEnabled(enabled: Boolean) {
        val current = readSettings() ?: return
        writeAllSettings(current.copy(budgetAlerts = enabled))
    }

    fun setDailyReminderEnabled(enabled: Boolean) {
        val current = readSettings() ?: return
        writeAllSettings(current.copy(dailyReminder = enabled))
    }

    fun setBadgeNotificationsEnabled(enabled: Boolean) {
        val current = readSettings() ?: return
        writeAllSettings(current.copy(badgeNotifications = enabled))
    }

    // ---------- Tutorial completion ----------

    fun setTutorialCompleted(completed: Boolean) {
        val userId = getCurrentUserId()
        if (userId == -1) return
        val user = userRepo.getUserById(userId) ?: return
        userRepo.updateUser(user.copy(tutorialCompleted = completed))
    }

    fun isTutorialCompleted(): Boolean {
        val userId = getCurrentUserId()
        if (userId == -1) return false
        return userRepo.getUserById(userId)?.tutorialCompleted ?: false
    }

    // Quick win tracking
    fun getLastExpenseDate(): Int = sharedPrefs.getInt("last_expense_date", 0)
    fun setLastExpenseDate(dayOfYear: Int) {
        sharedPrefs.edit().putInt("last_expense_date", dayOfYear).apply()
    }

    fun getNoSpendDaysCount(): Int = sharedPrefs.getInt("no_spend_days_count", 0)
    fun setNoSpendDaysCount(count: Int) {
        sharedPrefs.edit().putInt("no_spend_days_count", count).apply()
    }

    fun getLastWeeklyReviewDate(): Int = sharedPrefs.getInt("last_weekly_review", 0)
    fun setLastWeeklyReviewDate(weekOfYear: Int) {
        sharedPrefs.edit().putInt("last_weekly_review", weekOfYear).apply()
    }
}