// com/spendid/app/util/NotificationHelper.kt
package com.spendid.app.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.spendid.app.ui.activities.MainActivity
import java.util.Locale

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val budgetChannel = NotificationChannel(
                CHANNEL_BUDGET_ALERTS,
                "Budget Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Personalized warnings and alerts about your budget"
                enableLights(true)
                lightColor = Color.RED
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 200, 300)
                setShowBadge(true)
            }

            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                "Daily Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Personalized daily reminders based on your goals"
                enableVibration(true)
                setShowBadge(true)
            }

            val achievementChannel = NotificationChannel(
                CHANNEL_ACHIEVEMENTS,
                "Achievements",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Celebrate your financial wins"
                enableVibration(true)
                setShowBadge(true)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannels(
                listOf(budgetChannel, reminderChannel, achievementChannel)
            )
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    private fun safeNotify(id: Int, notification: android.app.Notification) {
        try {
            if (hasNotificationPermission()) {
                NotificationManagerCompat.from(context).notify(id, notification)
            } else {
                Log.w("NotificationHelper", "Cannot send notification $id - permission not granted")
            }
        } catch (e: SecurityException) {
            Log.e("NotificationHelper", "SecurityException sending notification $id", e)
        }
    }

    fun sendBudgetWarningNotification(percentageUsed: Int, spentAmount: Double, budgetAmount: Double) {
        if (!userPrefs.areBudgetAlertsEnabled()) return
        if (!hasNotificationPermission()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "expenses")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(messages.warningTitle)
            .setContentText(String.format(Locale.getDefault(), "%d%% of budget used (R%.2f/R%.2f)", percentageUsed, spentAmount, budgetAmount))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(String.format(Locale.getDefault(), "%s\n\nYou've spent R%.2f out of your R%.2f budget.", messages.warningMessage, spentAmount, budgetAmount)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(notificationSound)
            .setVibrate(longArrayOf(0, 300, 200, 300))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_BUDGET_WARNING, notification)
    }

    fun sendBudgetExceededNotification(spentAmount: Double, budgetAmount: Double) {
        if (!userPrefs.areBudgetAlertsEnabled()) return
        if (!hasNotificationPermission()) return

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

        val notificationSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(messages.exceededTitle)
            .setContentText(String.format(Locale.getDefault(), "Exceeded by R%.2f", overspent))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(String.format(Locale.getDefault(), "%s\n\nSpent: R%.2f\nBudget: R%.2f\nOver by: R%.2f", messages.exceededMessage, spentAmount, budgetAmount, overspent)))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(notificationSound)
            .setVibrate(longArrayOf(0, 500, 200, 500))
            .setAutoCancel(false)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .build()

        safeNotify(NOTIFICATION_BUDGET_EXCEEDED, notification)
    }

    fun sendDailyReminderNotification() {
        if (!userPrefs.isDailyReminderEnabled()) return
        if (!hasNotificationPermission()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "add_expense")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(messages.reminderTitle)
            .setContentText(messages.reminderMessage)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSound(notificationSound)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_DAILY_REMINDER, notification)
    }

    fun sendSavingAchievementNotification(daysUnderBudget: Int) {
        if (!userPrefs.areBadgeNotificationsEnabled()) return
        if (!hasNotificationPermission()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "reports")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(messages.achievementTitle)
            .setContentText(String.format(Locale.getDefault(), "%d days under budget! 🎉", daysUnderBudget))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(messages.achievementMessage))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSound(notificationSound)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_SAVING_ACHIEVEMENT, notification)
    }

    fun sendUnderBudgetEncouragement(percentageSaved: Double) {
        if (!userPrefs.areBadgeNotificationsEnabled()) return
        if (!hasNotificationPermission()) return

        val messages = getPersonalizedMessages()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "reports")
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(messages.encouragementTitle)
            .setContentText(String.format(Locale.getDefault(), "%.1f%% of budget remaining! 💎", percentageSaved))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(messages.encouragementMessage))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSound(notificationSound)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_BUDGET_ACHIEVEMENT, notification)
    }
}