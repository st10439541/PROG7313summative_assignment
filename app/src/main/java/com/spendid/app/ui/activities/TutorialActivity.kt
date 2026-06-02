package com.spendid.app.ui.activities

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.R
import com.spendid.app.ui.fragments.tutorial.Step1Fragment
import com.spendid.app.ui.fragments.tutorial.Step2Fragment
import com.spendid.app.ui.fragments.tutorial.Step3Fragment
import com.spendid.app.ui.fragments.tutorial.Step4Fragment
import com.spendid.app.ui.adapters.TutorialPagerAdapter
import com.spendid.app.data.repository.UserRepository
import com.spendid.app.data.sync.FirebaseSyncManager
import com.spendid.app.util.NotificationScheduler
import com.spendid.app.util.UserPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class TutorialActivity : AppCompatActivity() {

    private lateinit var viewPager: ViewPager2
    private lateinit var btnBack: MaterialButton
    private lateinit var btnNext: MaterialButton
    private lateinit var btnSkip: TextView
    private lateinit var stepIndicator: TextView
    private lateinit var title: TextView
    private lateinit var dot1: View
    private lateinit var dot2: View
    private lateinit var dot3: View
    private lateinit var dot4: View

    private var userId: Int = -1
    private var username: String = ""

    private val userRepository by lazy { UserRepository(DatabaseHelper.getInstance(this)) }
    private val budgetRepository by lazy { BudgetRepository(DatabaseHelper.getInstance(this), this) }

    /**
     * FIXED: Prevents double-submission race condition
     */
    private var isProcessing = false

    /**
     * Snapshot of what the user picked across the four tutorial steps.
     * Captured at "GET STARTED" so that an async permission dialog can't
     * race against the user backing into the tutorial.
     */
    private data class TutorialChoices(
        val userName: String,
        val salary: Double,
        val financialGoal: String,
        val spendingHabit: String,
        val budgetAlerts: Boolean,
        val dailyReminder: Boolean,
        val badgeNotifications: Boolean
    )

    private var pendingChoices: TutorialChoices? = null

    /**
     * Triggered after the OS notification-permission dialog closes.
     * We persist tutorial settings either way — the toggles reflect what
     * the USER wanted; if the OS denied the actual permission, the
     * NotificationHelper's per-send permission check will quietly drop them.
     */
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingChoices?.let { saveAndNavigate(it) }
        pendingChoices = null
        isProcessing = false  // FIXED: Reset processing flag
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tutorial)

        userId = intent.getIntExtra("USER_ID", -1)
        username = intent.getStringExtra("USERNAME") ?: ""

        viewPager = findViewById(R.id.viewPager)
        btnBack = findViewById(R.id.btnBack)
        btnNext = findViewById(R.id.btnNext)
        btnSkip = findViewById(R.id.btnSkip)
        stepIndicator = findViewById(R.id.stepIndicator)
        title = findViewById(R.id.title)
        dot1 = findViewById(R.id.dot1)
        dot2 = findViewById(R.id.dot2)
        dot3 = findViewById(R.id.dot3)
        dot4 = findViewById(R.id.dot4)

        val adapter = TutorialPagerAdapter(this)
        viewPager.adapter = adapter

        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateUIForStep(position)
            }
        })

        btnBack.setOnClickListener {
            if (viewPager.currentItem > 0) {
                viewPager.currentItem = viewPager.currentItem - 1
            }
        }

        btnNext.setOnClickListener {
            if (viewPager.currentItem < adapter.itemCount - 1) {
                viewPager.currentItem = viewPager.currentItem + 1
            } else {
                completeTutorial()
            }
        }

        btnSkip.setOnClickListener {
            completeTutorial()
        }
    }

    private fun updateUIForStep(position: Int) {
        val isFirst = position == 0
        val isLast = position == 3
        btnBack.isGone = isFirst
        btnNext.text = if (isLast) "GET STARTED →" else "NEXT →"
        stepIndicator.text = "STEP ${position + 1} OF 4"
        title.text = when (position) {
            0 -> "Welcome to\nSPENDID"
            1 -> "Your financial goal"
            2 -> "Spending habits"
            3 -> "Preferences"
            else -> ""
        }
        dot1.setBackgroundResource(if (position == 0) R.drawable.bg_dot_selected else R.drawable.bg_dot_unselected)
        dot2.setBackgroundResource(if (position == 1) R.drawable.bg_dot_selected else R.drawable.bg_dot_unselected)
        dot3.setBackgroundResource(if (position == 2) R.drawable.bg_dot_selected else R.drawable.bg_dot_unselected)
        dot4.setBackgroundResource(if (position == 3) R.drawable.bg_dot_selected else R.drawable.bg_dot_unselected)
    }

    private fun completeTutorial() {
        //Prevent double-submission race condition
        if (isProcessing) {
            Log.w("TutorialActivity", "Already processing tutorial completion, ignoring duplicate call")
            return
        }
        isProcessing = true

        // Snapshot what the user picked from every step
        val step1 = supportFragmentManager.findFragmentByTag("f0") as? Step1Fragment
        val step2 = supportFragmentManager.findFragmentByTag("f1") as? Step2Fragment
        val step3 = supportFragmentManager.findFragmentByTag("f2") as? Step3Fragment
        val step4 = supportFragmentManager.findFragmentByTag("f3") as? Step4Fragment

        val choices = TutorialChoices(
            userName = step1?.getUserName() ?: username,
            salary = step1?.getSalary() ?: 0.0,
            financialGoal = step2?.getSelectedGoal() ?: "Save more money",
            spendingHabit = step3?.getSelectedHabit() ?: "Mostly in control",
            budgetAlerts = step4?.getBudgetAlerts() ?: true,
            dailyReminder = step4?.getDailyReminder() ?: true,
            badgeNotifications = step4?.getBadgeNotifications() ?: false
        )

        val wantsNotifications =
            choices.budgetAlerts || choices.dailyReminder || choices.badgeNotifications

        val needsSystemPermission =
            wantsNotifications &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this, Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED

        if (needsSystemPermission) {
            // The system permission dialog appears. saveAndNavigate runs
            // after it closes, regardless of the user's choice.
            pendingChoices = choices
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Either the user opted out of notifications, or we're on an
            // older Android version where no runtime permission is needed,
            // or it was already granted.
            saveAndNavigate(choices)
        }
    }

    private fun saveAndNavigate(choices: TutorialChoices) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val user = userRepository.getUserById(userId)
                if (user != null) {
                    userRepository.updateTutorialOptions(
                        userId = userId,
                        financialGoal = choices.financialGoal,
                        spendingHabit = choices.spendingHabit,
                        budgetAlerts = choices.budgetAlerts,
                        dailyReminder = choices.dailyReminder,
                        badgeNotifications = choices.badgeNotifications
                    )
                    userRepository.updateUser(user.copy(tutorialCompleted = true))
                }

                if (choices.userName.isNotEmpty()) {
                    userRepository.setDisplayName(userId, choices.userName)
                }

                if (choices.salary > 0) {
                    val calendar = Calendar.getInstance()
                    budgetRepository.saveBudget(
                        choices.salary,
                        calendar.get(Calendar.MONTH),
                        calendar.get(Calendar.YEAR)
                    )
                }
            }

            val userPrefs = UserPreferencesManager(this@TutorialActivity)
            userPrefs.setCurrentUserId(userId)
            userPrefs.setLoggedIn(true)
            userPrefs.setTutorialCompleted(true)

            if (choices.dailyReminder) {
                NotificationScheduler.scheduleDailyReminder(this@TutorialActivity)
            }

            // Sync tutorial data to Firebase
            try {
                FirebaseSyncManager(this@TutorialActivity)
                    .pushUserProfile(
                        displayName = if (choices.userName.isNotEmpty()) choices.userName else username,
                        financialGoal = choices.financialGoal,
                        spendingHabit = choices.spendingHabit,
                        budgetAlerts = choices.budgetAlerts,
                        dailyReminder = choices.dailyReminder,
                        badgeNotifications = choices.badgeNotifications,
                        tutorialCompleted = true
                    )
            } catch (e: Exception) {
                Log.e("FirebaseSync", "Failed to sync tutorial properties to cloud profile node", e)
            }

            startActivity(Intent(this@TutorialActivity, MainActivity::class.java).apply {
                putExtra(
                    "USERNAME",
                    if (choices.userName.isNotEmpty()) choices.userName else username
                )
            })
            finish()
        }
    }
}