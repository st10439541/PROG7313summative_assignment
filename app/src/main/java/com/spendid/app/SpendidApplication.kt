package com.spendid.app

import android.app.Application
import com.spendid.app.util.NotificationHelper

/**
 * Application-wide initialisation.
 *
 * Instantiating NotificationHelper here runs its init block, which calls
 * createNotificationChannels(). Channels MUST exist before any notification
 * is sent on API 26+, otherwise the system silently drops them.
 *
 * Doing it in Application.onCreate guarantees channels are ready before
 * any Activity, BroadcastReceiver, or AlarmManager callback runs.
 *
 * REQUIRES manifest registration:
 *
 *   <application
 *       android:name=".SpendidApplication"
 *       ... >
 */
class SpendidApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper(this)
    }
}