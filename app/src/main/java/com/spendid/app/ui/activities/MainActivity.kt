package com.spendid.app.ui.activities

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.spendid.app.ui.fragments.ExpensesFragment
import com.spendid.app.ui.fragments.HomeFragment
import com.spendid.app.ui.fragments.ProfileFragment
import com.spendid.app.R
import com.spendid.app.ui.fragments.ReportsFragment
import com.spendid.app.util.NotificationHelper
import com.spendid.app.util.UserPreferencesManager

class MainActivity : AppCompatActivity() {

    private lateinit var navHome: LinearLayout
    private lateinit var navExpenses: LinearLayout
    private lateinit var navAdd: TextView
    private lateinit var navReports: LinearLayout
    private lateinit var navProfile: LinearLayout

    private var currentUsername: String = ""

    private lateinit var userPrefs: UserPreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // Safety net — channels should already exist (SpendidApplication
        // creates them at process start). This re-instantiation is a no-op
        // cost-wise but covers the case where someone forgets to register
        // SpendidApplication in the manifest.
        NotificationHelper(applicationContext)

        userPrefs = UserPreferencesManager(this)
        // Source of truth is the DB — falls back to the login username if
        // displayName isn't set, and finally to "User" if nothing is logged
        // in. Previously we trusted the intent extra, which lost the typed
        // tutorial name on every relaunch.
        currentUsername = userPrefs.getDisplayName()

        navHome = findViewById(R.id.navHome)
        navExpenses = findViewById(R.id.navExpenses)
        navAdd = findViewById(R.id.navAdd)
        navReports = findViewById(R.id.navReports)
        navProfile = findViewById(R.id.navProfile)

        setupClickListeners()

        if (savedInstanceState == null) {
            loadFragment(HomeFragment.newInstance(currentUsername))
            highlightNavItem(navHome)
        } else {
            highlightCurrentMenuItem()
        }

        // NOTE: notification permission is requested ONCE in TutorialActivity
        // when the user enables notification toggles. MainActivity does NOT
        // pop any in-app dialog. If permission was denied, the user can
        // re-enable it via system settings — surfacing that path is a
        // ProfileFragment concern.
    }

    private fun setupClickListeners() {
        navHome.setOnClickListener {
            loadFragment(HomeFragment.newInstance(currentUsername))
            highlightNavItem(navHome)
        }

        navExpenses.setOnClickListener {
            loadFragment(ExpensesFragment())
            highlightNavItem(navExpenses)
        }

        navAdd.setOnClickListener {
            startActivity(Intent(this, AddExpenseActivity::class.java))
        }

        navReports.setOnClickListener {
            loadFragment(ReportsFragment())
            highlightNavItem(navReports)
        }

        navProfile.setOnClickListener {
            loadFragment(ProfileFragment.newInstance(currentUsername))
            highlightNavItem(navProfile)
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.contentContainer, fragment)
            .commit()
    }

    private fun highlightNavItem(selectedNav: LinearLayout) {
        val allNav = listOf(navHome, navExpenses, navReports, navProfile)
        allNav.forEach { nav ->
            val textView = nav.getChildAt(1) as? TextView
            val color = if (nav == selectedNav) R.color.forest else R.color.hint_text
            textView?.setTextColor(getColor(color))
        }
    }

    private fun highlightCurrentMenuItem() {
        val selected = intent.getStringExtra("selected_nav_item") ?: "home"
        when (selected) {
            "home" -> highlightNavItem(navHome)
            "expenses" -> highlightNavItem(navExpenses)
            "profile" -> highlightNavItem(navProfile)
            else -> highlightNavItem(navHome)
        }
    }

    fun navigateToReports() {
        loadFragment(ReportsFragment())
        highlightNavItem(navReports)
    }

    override fun onResume() {
        super.onResume()
        // Pick up name changes made on the Profile tab
        currentUsername = userPrefs.getDisplayName()
        logNotificationDebugInfo()
    }

    private fun logNotificationDebugInfo() {
        Log.d("NOTIFICATION_DEBUG", "=== MAIN ACTIVITY RESUMED ===")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_BUDGET_ALERTS)
            Log.d("NOTIFICATION_DEBUG", "Channel exists: ${channel != null}")
            Log.d("NOTIFICATION_DEBUG", "Channel importance: ${channel?.importance}")
        }

        val userPrefs = UserPreferencesManager(this)
        Log.d("NOTIFICATION_DEBUG", "User logged in: ${userPrefs.isLoggedIn()}")
        Log.d("NOTIFICATION_DEBUG", "Tutorial completed: ${userPrefs.isTutorialCompleted()}")
        Log.d("NOTIFICATION_DEBUG", "Budget alerts enabled: ${userPrefs.areBudgetAlertsEnabled()}")
        Log.d("NOTIFICATION_DEBUG", "Daily reminder enabled: ${userPrefs.isDailyReminderEnabled()}")
        Log.d("NOTIFICATION_DEBUG", "Badge notifications: ${userPrefs.areBadgeNotificationsEnabled()}")
        Log.d("NOTIFICATION_DEBUG", "Financial goal: ${userPrefs.getFinancialGoal()}")
        Log.d("NOTIFICATION_DEBUG", "Spending habit: ${userPrefs.getSpendingHabit()}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            Log.d("NOTIFICATION_DEBUG", "Notification permission granted: $hasPermission")
        }

        Log.d("NOTIFICATION_DEBUG", "=============================")
    }

    fun testNotification() {
        Log.d("NOTIFICATION_DEBUG", "Testing notification directly...")
        NotificationHelper(this).sendBudgetExceededNotification(5500.0, 5000.0)
    }
}