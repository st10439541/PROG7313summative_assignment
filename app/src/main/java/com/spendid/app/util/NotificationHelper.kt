// com/spendid/app/util/NotificationHelper.kt
package com.spendid.app.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.spendid.app.R
import com.spendid.app.ui.activities.MainActivity

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_BUDGET_ALERTS = "budget_alerts"
        const val CHANNEL_REMINDERS = "daily_reminders"
        const val CHANNEL_ACHIEVEMENTS = "achievements"

        const val NOTIFICATION_BUDGET_WARNING = 1
        const val NOTIFICATION_BUDGET_EXCEEDED = 2
        const val NOTIFICATION_DAILY_REMINDER = 3
        const val NOTIFICATION_SAVING_ACHIEVEMENT = 4
        const val NOTIFICATION_BUDGET_ACHIEVEMENT = 5
    }

    private val userPrefs = UserPreferencesManager(context)
    private val messageGenerator = PersonalizedMessageGenerator()

    private fun getPersonalizedMessages(): PersonalizedMessageGenerator.PersonalizedMessages {
        val goal = userPrefs.getFinancialGoal()
        val habit = userPrefs.getSpendingHabit()
        return messageGenerator.generateMessages(goal, habit)
    }

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val budgetChannel = NotificationChannel(
            CHANNEL_BUDGET_ALERTS,
            "Budget Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Personalized warnings and alerts about your budget"
            enableVibration(true)
        }

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Daily Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Personalized daily reminders based on your goals"
            enableVibration(true)
        }

        val achievementChannel = NotificationChannel(
            CHANNEL_ACHIEVEMENTS,
            "Achievements",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Celebrate your financial wins"
            enableVibration(true)
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannels(
            listOf(budgetChannel, reminderChannel, achievementChannel)
        )
    }

    fun sendBudgetWarningNotification(percentageUsed: Int, spentAmount: Double, budgetAmount: Double) {
        if (!userPrefs.areBudgetAlertsEnabled()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "expenses")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(messages.warningTitle)
            .setContentText("$percentageUsed% of budget used (R${String.format("%.2f", spentAmount)}/R${String.format("%.2f", budgetAmount)})")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("${messages.warningMessage}\n\nYou've spent R${String.format("%.2f", spentAmount)} out of your R${String.format("%.2f", budgetAmount)} budget."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIFICATION_BUDGET_WARNING, notification)
        }
    }

    fun sendBudgetExceededNotification(spentAmount: Double, budgetAmount: Double) {
        if (!userPrefs.areBudgetAlertsEnabled()) return

        val messages = getPersonalizedMessages()
        val overspent = spentAmount - budgetAmount

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "expenses")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(messages.exceededTitle)
            .setContentText("Exceeded by R${String.format("%.2f", overspent)}")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("${messages.exceededMessage}\n\nSpent: R${String.format("%.2f", spentAmount)}\nBudget: R${String.format("%.2f", budgetAmount)}\nOver by: R${String.format("%.2f", overspent)}"))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(pendingIntent)
            .setAutoCancel(false)
            .build()

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIFICATION_BUDGET_EXCEEDED, notification)
        }
    }

    fun sendDailyReminderNotification() {
        if (!userPrefs.isDailyReminderEnabled()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "add_expense")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(messages.reminderTitle)
            .setContentText(messages.reminderMessage)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIFICATION_DAILY_REMINDER, notification)
        }
    }

    fun sendSavingAchievementNotification(daysUnderBudget: Int) {
        if (!userPrefs.areBadgeNotificationsEnabled()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "reports")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(messages.achievementTitle)
            .setContentText("$daysUnderBudget days under budget! 🎉")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(messages.achievementMessage.replace("$daysUnderBudget", daysUnderBudget.toString())))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIFICATION_SAVING_ACHIEVEMENT, notification)
        }
    }

    fun sendUnderBudgetEncouragement(percentageSaved: Double) {
        if (!userPrefs.areBadgeNotificationsEnabled()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "reports")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(messages.encouragementTitle)
            .setContentText("${String.format("%.1f", percentageSaved)}% of budget remaining! 💎")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(messages.encouragementMessage))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIFICATION_BUDGET_ACHIEVEMENT, notification)
        }
    }
}