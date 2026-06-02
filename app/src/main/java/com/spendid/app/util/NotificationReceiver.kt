package com.spendid.app.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.ExpenseRepository
import java.util.Calendar

class NotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d("NOTIFICATION_DEBUG", "NotificationReceiver triggered with action: ${intent.action}")

        val dbHelper = DatabaseHelper.getInstance(context)
        val notificationHelper = NotificationHelper(context)
        val userPrefs = UserPreferencesManager(context)

        if (!userPrefs.isLoggedIn()) {
            Log.d("NOTIFICATION_DEBUG", "User not logged in, skipping notifications")
            return
        }
        if (!userPrefs.isTutorialCompleted()) {
            Log.d("NOTIFICATION_DEBUG", "Tutorial not completed, skipping notifications")
            return
        }

        when (intent.action) {
            "DAILY_REMINDER" -> {
                if (userPrefs.isDailyReminderEnabled()) {
                    notificationHelper.sendDailyReminderNotification()
                }
            }
            "BUDGET_CHECK" -> {
                if (userPrefs.areBudgetAlertsEnabled() || userPrefs.areBadgeNotificationsEnabled()) {
                    checkBudgetAndNotify(context, dbHelper, notificationHelper)
                }
            }
        }
    }

    private fun checkBudgetAndNotify(
        context: Context,
        dbHelper: DatabaseHelper,
        notificationHelper: NotificationHelper
    ) {
        val budgetRepo = BudgetRepository(dbHelper, context)
        val expenseRepo = ExpenseRepository(dbHelper, context)

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val budget = budgetRepo.getBudget(currentMonth, currentYear) ?: run {
            Log.d("NOTIFICATION_DEBUG", "No budget set for current month")
            return
        }

        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)
        val daysUnderBudget = expenseRepo.getDaysUnderBudget()

        // The user's effective spending limit is their maxGoal if they've set
        // one, otherwise their full monthly salary. Previously this always
        // used the full salary, so a R1800 spend against a R2000 cap looked
        // like "55% of budget remaining" when it should have been a warning.
        val maxGoal = budget.maxGoal ?: 0.0
        val effectiveCap = if (maxGoal > 0) maxGoal else budget.amount

        if (effectiveCap <= 0) {
            Log.d("NOTIFICATION_DEBUG", "No usable spending cap")
            return
        }

        val percentageUsed = (totalExpenses / effectiveCap) * 100
        Log.d("NOTIFICATION_DEBUG", "Cap: $effectiveCap, spent: $totalExpenses, used: $percentageUsed%")

        when {
            percentageUsed >= 100 -> {
                Log.d("NOTIFICATION_DEBUG", "Sending cap-exceeded notification")
                notificationHelper.sendBudgetExceededNotification(totalExpenses, effectiveCap)
            }
            percentageUsed >= 80 -> {
                Log.d("NOTIFICATION_DEBUG", "Sending cap-warning notification")
                notificationHelper.sendBudgetWarningNotification(
                    percentageUsed.toInt(), totalExpenses, effectiveCap
                )
            }
            percentageUsed <= 50 -> {
                Log.d("NOTIFICATION_DEBUG", "Sending under-cap encouragement")
                notificationHelper.sendUnderBudgetEncouragement(100 - percentageUsed)

                if (daysUnderBudget > 0 && daysUnderBudget % 7 == 0) {
                    notificationHelper.sendSavingAchievementNotification(daysUnderBudget)
                }
            }
            else -> {
                Log.d("NOTIFICATION_DEBUG", "No notification needed (50-80% of cap)")
            }
        }
    }
}