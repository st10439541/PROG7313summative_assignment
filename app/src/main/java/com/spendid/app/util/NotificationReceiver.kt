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

        // Singleton — no more leaked connections from every broadcast
        val dbHelper = DatabaseHelper.getInstance(context)
        val notificationHelper = NotificationHelper(context)
        val userPrefs = UserPreferencesManager(context)

        Log.d("NOTIFICATION_DEBUG", "Is logged in: ${userPrefs.isLoggedIn()}")
        Log.d("NOTIFICATION_DEBUG", "Tutorial completed: ${userPrefs.isTutorialCompleted()}")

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
                Log.d("NOTIFICATION_DEBUG", "Processing daily reminder")
                if (userPrefs.isDailyReminderEnabled()) {
                    Log.d("NOTIFICATION_DEBUG", "Daily reminder is enabled, sending...")
                    notificationHelper.sendDailyReminderNotification()
                } else {
                    Log.d("NOTIFICATION_DEBUG", "Daily reminder is disabled")
                }
            }
            "BUDGET_CHECK" -> {
                Log.d("NOTIFICATION_DEBUG", "Processing budget check")
                if (userPrefs.areBudgetAlertsEnabled() || userPrefs.areBadgeNotificationsEnabled()) {
                    checkBudgetAndNotify(dbHelper, notificationHelper)
                } else {
                    Log.d("NOTIFICATION_DEBUG", "Budget alerts and badge notifications are disabled")
                }
            }
        }
    }

    private fun checkBudgetAndNotify(
        dbHelper: DatabaseHelper,
        notificationHelper: NotificationHelper
    ) {
        val budgetRepo = BudgetRepository(dbHelper)
        val expenseRepo = ExpenseRepository(dbHelper)

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val budget = budgetRepo.getBudget(currentMonth, currentYear)
        Log.d("NOTIFICATION_DEBUG", "Budget: ${budget?.amount}")

        if (budget == null) {
            Log.d("NOTIFICATION_DEBUG", "No budget set for current month")
            return
        }

        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)
        Log.d("NOTIFICATION_DEBUG", "Total expenses: $totalExpenses")

        val daysUnderBudget = expenseRepo.getDaysUnderBudget()
        Log.d("NOTIFICATION_DEBUG", "Days under budget: $daysUnderBudget")

        val percentageUsed = if (budget.amount > 0) {
            (totalExpenses / budget.amount) * 100
        } else 0.0

        Log.d("NOTIFICATION_DEBUG", "Percentage used: $percentageUsed")

        when {
            percentageUsed >= 100 -> {
                Log.d("NOTIFICATION_DEBUG", "Sending budget exceeded notification")
                notificationHelper.sendBudgetExceededNotification(totalExpenses, budget.amount)
            }
            percentageUsed >= 80 -> {
                Log.d("NOTIFICATION_DEBUG", "Sending budget warning notification")
                notificationHelper.sendBudgetWarningNotification(
                    percentageUsed.toInt(),
                    totalExpenses,
                    budget.amount
                )
            }
            percentageUsed <= 50 -> {
                Log.d("NOTIFICATION_DEBUG", "Sending under budget encouragement")
                notificationHelper.sendUnderBudgetEncouragement(100 - percentageUsed)

                if (daysUnderBudget > 0 && daysUnderBudget % 7 == 0) {
                    Log.d("NOTIFICATION_DEBUG", "Sending streak achievement")
                    notificationHelper.sendSavingAchievementNotification(daysUnderBudget)
                }
            }
            else -> {
                Log.d("NOTIFICATION_DEBUG", "No notification needed (between 50-80%)")
            }
        }
    }
}