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
import android.annotation.SuppressLint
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
        return messageGenerator.generateMessages(
            userPrefs.getFinancialGoal(),
            userPrefs.getSpendingHabit()
        )
    }

    init {
        createNotificationChannels()
    }
    @SuppressLint("MissingPermission")
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val budgetChannel = NotificationChannel(
                CHANNEL_BUDGET_ALERTS, "Budget Alerts", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Warnings and alerts about your spending target"
                enableLights(true); lightColor = Color.RED
                enableVibration(true); vibrationPattern = longArrayOf(0, 300, 200, 300)
                setShowBadge(true)
            }
            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS, "Daily Reminders", NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily reminders to track your spending"
                enableVibration(true); setShowBadge(true)
            }
            val achievementChannel = NotificationChannel(
                CHANNEL_ACHIEVEMENTS, "Achievements", NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Celebrate your financial wins"
                enableVibration(true); setShowBadge(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannels(listOf(budgetChannel, reminderChannel, achievementChannel))
        }
    }
    @SuppressLint("MissingPermission")
    private fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    private fun safeNotify(id: Int, notification: android.app.Notification) {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w("NotificationHelper", "Cannot send notification $id - POST_NOTIFICATIONS permission not granted")
                return
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            Log.e("NotificationHelper", "SecurityException sending notification $id", e)
        }
    }
    @SuppressLint("MissingPermission")
    private fun contentIntentTo(target: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", target)
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * @param spentAmount  total spent this month
     * @param capAmount    the user's spending target (maxGoal, or salary if unset)
     */
    @SuppressLint("MissingPermission")
    fun sendBudgetWarningNotification(percentageUsed: Int, spentAmount: Double, capAmount: Double) {
        if (!userPrefs.areBudgetAlertsEnabled() || !hasNotificationPermission()) return
        val messages = getPersonalizedMessages()
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(messages.warningTitle)
            .setContentText(String.format(Locale.getDefault(),
                "%d%% of your spending target used (R%.2f/R%.2f)", percentageUsed, spentAmount, capAmount))
            .setStyle(NotificationCompat.BigTextStyle().bigText(String.format(Locale.getDefault(),
                "%s\n\nYou've spent R%.2f of your R%.2f target.", messages.warningMessage, spentAmount, capAmount)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(sound)
            .setVibrate(longArrayOf(0, 300, 200, 300))
            .setAutoCancel(true)
            .setContentIntent(contentIntentTo("expenses"))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_BUDGET_WARNING, notification)
    }

    /**
     * @param capAmount the user's spending target (maxGoal, or salary if unset)
     */
    @SuppressLint("MissingPermission")
    fun sendBudgetExceededNotification(spentAmount: Double, capAmount: Double) {
        if (!userPrefs.areBudgetAlertsEnabled() || !hasNotificationPermission()) return
        val messages = getPersonalizedMessages()
        val overspent = spentAmount - capAmount
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(messages.exceededTitle)
            .setContentText(String.format(Locale.getDefault(), "Over your target by R%.2f", overspent))
            .setStyle(NotificationCompat.BigTextStyle().bigText(String.format(Locale.getDefault(),
                "%s\n\nSpent: R%.2f\nTarget: R%.2f\nOver by: R%.2f",
                messages.exceededMessage, spentAmount, capAmount, overspent)))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(sound)
            .setVibrate(longArrayOf(0, 500, 200, 500))
            .setAutoCancel(false)
            .setContentIntent(contentIntentTo("expenses"))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .build()

        safeNotify(NOTIFICATION_BUDGET_EXCEEDED, notification)
    }

    @SuppressLint("MissingPermission")
    fun sendDailyReminderNotification() {
        if (!userPrefs.isDailyReminderEnabled() || !hasNotificationPermission()) return
        val messages = getPersonalizedMessages()
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(messages.reminderTitle)
            .setContentText(messages.reminderMessage)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSound(sound)
            .setAutoCancel(true)
            .setContentIntent(contentIntentTo("add_expense"))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_DAILY_REMINDER, notification)
    }

    @SuppressLint("MissingPermission")
    fun sendSavingAchievementNotification(daysUnderBudget: Int) {
        if (!userPrefs.areBadgeNotificationsEnabled() || !hasNotificationPermission()) return
        val messages = getPersonalizedMessages()
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(messages.achievementTitle)
            .setContentText(String.format(Locale.getDefault(), "%d days under budget! 🎉", daysUnderBudget))
            .setStyle(NotificationCompat.BigTextStyle().bigText(messages.achievementMessage))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSound(sound)
            .setAutoCancel(true)
            .setContentIntent(contentIntentTo("reports"))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_SAVING_ACHIEVEMENT, notification)
    }

    /**
     * @param percentageRemaining percent of the spending TARGET still available
     */
    @SuppressLint("MissingPermission")
    fun sendUnderBudgetEncouragement(percentageRemaining: Double) {
        if (!userPrefs.areBadgeNotificationsEnabled() || !hasNotificationPermission()) return
        val messages = getPersonalizedMessages()
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(messages.encouragementTitle)
            .setContentText(String.format(Locale.getDefault(),
                "%.1f%% of your spending target remaining 💎", percentageRemaining))
            .setStyle(NotificationCompat.BigTextStyle().bigText(messages.encouragementMessage))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSound(sound)
            .setAutoCancel(true)
            .setContentIntent(contentIntentTo("reports"))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        safeNotify(NOTIFICATION_BUDGET_ACHIEVEMENT, notification)
    }
}