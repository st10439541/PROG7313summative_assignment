// com/spendid/app/util/NotificationReceiver.kt
package com.spendid.app.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.ExpenseRepository
import java.util.Calendar

class NotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val dbHelper = DatabaseHelper(context)
        val notificationHelper = NotificationHelper(context)
        val userPrefs = UserPreferencesManager(context)

        if (!userPrefs.isLoggedIn() || !userPrefs.isTutorialCompleted()) return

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
        val budgetRepo = BudgetRepository(dbHelper)
        val expenseRepo = ExpenseRepository(dbHelper)

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val budget = budgetRepo.getBudget(currentMonth, currentYear) ?: return
        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)
        val daysUnderBudget = expenseRepo.getDaysUnderBudget()

        val percentageUsed = if (budget.amount > 0) {
            (totalExpenses / budget.amount) * 100
        } else 0.0

        when {
            percentageUsed >= 100 -> {
                notificationHelper.sendBudgetExceededNotification(totalExpenses, budget.amount)
            }
            percentageUsed >= 80 -> {
                notificationHelper.sendBudgetWarningNotification(
                    percentageUsed.toInt(),
                    totalExpenses,
                    budget.amount
                )
            }
            percentageUsed <= 50 -> {
                notificationHelper.sendUnderBudgetEncouragement(100 - percentageUsed)

                if (daysUnderBudget > 0 && daysUnderBudget % 7 == 0) {
                    notificationHelper.sendSavingAchievementNotification(daysUnderBudget)
                }
            }
        }
    }
}