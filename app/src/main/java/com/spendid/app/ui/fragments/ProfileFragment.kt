// com/spendid/app/ui/fragments/ProfileFragment.kt
package com.spendid.app.ui.fragments

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.spendid.app.R
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Budget
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.UserRepository
import com.spendid.app.ui.activities.LoginActivity
import com.spendid.app.ui.adapters.AchievementsAdapter
import com.spendid.app.util.GamificationManager
import com.spendid.app.util.NotificationScheduler
import com.spendid.app.util.UserPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Calendar
import java.util.Currency
import java.util.Locale

class ProfileFragment private constructor() : Fragment() {

    private var username: String = ""
    private lateinit var tvSalary: TextView
    private lateinit var tvTotalPoints: TextView
    private lateinit var tvPointsTier: TextView
    private lateinit var tvSavingsPoints: TextView
    private lateinit var tvStreakPoints: TextView
    private lateinit var tvGoalPoints: TextView
    private lateinit var tvReductionPoints: TextView
    private lateinit var rvAchievements: RecyclerView
    private lateinit var switchMasterNotifications: SwitchMaterial
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var gamificationManager: GamificationManager
    private lateinit var userPreferencesManager: UserPreferencesManager
    private lateinit var userRepository: UserRepository
    private var currentBudget: Budget? = null

    companion object {
        fun newInstance(username: String): ProfileFragment {
            val fragment = ProfileFragment()
            val args = Bundle()
            args.putString("USERNAME", username)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        username = arguments?.getString("USERNAME") ?: "User"
        val dbHelper = DatabaseHelper(requireContext())
        budgetRepository = BudgetRepository(dbHelper)
        gamificationManager = GamificationManager(requireContext())
        userPreferencesManager = UserPreferencesManager(requireContext())
        userRepository = UserRepository(dbHelper)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.activity_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initializeViews(view)
        setupRecyclerView()
        loadProfileData()
        setupClickListeners(view)
    }

    override fun onResume() {
        super.onResume()
        loadProfileData()
    }

    private fun initializeViews(view: View) {
        val profileName = view.findViewById<TextView>(R.id.profileName)
        profileName?.text = username

        val profileEmail = view.findViewById<TextView>(R.id.profileEmail)
        val email = "${username.lowercase().replace(" ", "")}@email.com"
        profileEmail?.text = email

        tvSalary = view.findViewById(R.id.tvSalary)
        tvTotalPoints = view.findViewById(R.id.tvTotalPoints)
        tvPointsTier = view.findViewById(R.id.tvPointsTier)
        tvSavingsPoints = view.findViewById(R.id.tvSavingsPoints)
        tvStreakPoints = view.findViewById(R.id.tvStreakPoints)
        tvGoalPoints = view.findViewById(R.id.tvGoalPoints)
        tvReductionPoints = view.findViewById(R.id.tvReductionPoints)
        rvAchievements = view.findViewById(R.id.rvAchievements)
        switchMasterNotifications = view.findViewById(R.id.switchMasterNotifications)
    }

    private fun setupRecyclerView() {
        rvAchievements.layoutManager = LinearLayoutManager(context)
    }

    private fun loadProfileData() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                currentBudget = budgetRepository.getCurrentBudget()

                val notificationsEnabled = userPreferencesManager.areBudgetAlertsEnabled() ||
                        userPreferencesManager.isDailyReminderEnabled() ||
                        userPreferencesManager.areBadgeNotificationsEnabled()

                val pointsBreakdown = gamificationManager.calculatePoints()

                withContext(Dispatchers.Main) {
                    val salaryAmount = currentBudget?.amount ?: 0.0
                    val formatter = NumberFormat.getCurrencyInstance(Locale("en", "ZA"))
                    formatter.currency = Currency.getInstance("ZAR")
                    tvSalary.text = formatter.format(salaryAmount)

                    tvTotalPoints.text = "⭐ ${pointsBreakdown.totalPoints}"
                    tvPointsTier.text = pointsBreakdown.tier
                    tvSavingsPoints.text = pointsBreakdown.savingsPoints.toString()
                    tvStreakPoints.text = pointsBreakdown.streakPoints.toString()
                    tvGoalPoints.text = pointsBreakdown.goalPoints.toString()
                    tvReductionPoints.text = pointsBreakdown.spendingReductionPoints.toString()

                    val adapter = AchievementsAdapter(pointsBreakdown.achievements)
                    rvAchievements.adapter = adapter

                    switchMasterNotifications.isChecked = notificationsEnabled
                }
            }
        }
    }

    private fun setupClickListeners(view: View) {
        val salaryRow = view.findViewById<LinearLayout>(R.id.salaryRow)
        salaryRow?.setOnClickListener {
            showEditSalaryDialog()
        }

        val btnEditProfile = view.findViewById<LinearLayout>(R.id.btnEditProfile)
        btnEditProfile?.setOnClickListener {
            showEditProfileDialog()
        }

        switchMasterNotifications.setOnCheckedChangeListener { _, isChecked ->
            toggleAllNotifications(isChecked)
        }

        val btnAchievements = view.findViewById<LinearLayout>(R.id.btnAchievements)
        btnAchievements?.setOnClickListener {
            showAchievementsDetailDialog()
        }

        val btnLogout = view.findViewById<MaterialButton>(R.id.btnLogout)
        btnLogout?.setOnClickListener {
            performLogout()
        }
    }

    // In ProfileFragment.kt, replace the toggleAllNotifications method with this:
    private fun toggleAllNotifications(enabled: Boolean) {
        val userId = userPreferencesManager.getCurrentUserId()
        if (userId != -1) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    // Use updateTutorialOptions WITHOUT darkMode parameter
                    userRepository.updateTutorialOptions(
                        userId = userId,
                        financialGoal = userPreferencesManager.getFinancialGoal(),
                        spendingHabit = userPreferencesManager.getSpendingHabit(),
                        budgetAlerts = enabled,
                        dailyReminder = enabled,
                        badgeNotifications = enabled
                    )

                    if (enabled) {
                        NotificationScheduler.scheduleDailyReminder(requireContext())
                    } else {
                        NotificationScheduler.cancelDailyReminder(requireContext())
                    }
                }

                withContext(Dispatchers.Main) {
                    val message = if (enabled) {
                        "All notifications enabled"
                    } else {
                        "All notifications disabled"
                    }
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

                    loadProfileData()
                }
            }
        }
    }

    private fun showAchievementsDetailDialog() {
        lifecycleScope.launch {
            val pointsBreakdown = withContext(Dispatchers.IO) {
                gamificationManager.calculatePoints()
            }

            val achievements = pointsBreakdown.achievements
            val unlockedCount = achievements.count { it.unlocked }
            val totalCount = achievements.size

            val message = buildString {
                append("Achievements: $unlockedCount/$totalCount unlocked\n")
                append("Total Points: ${pointsBreakdown.totalPoints} ⭐\n")
                append("Tier: ${pointsBreakdown.tier}\n\n")
                achievements.forEach { achievement ->
                    val status = if (achievement.unlocked) "✅" else "🔒"
                    append("$status ${achievement.icon} ${achievement.title}\n")
                    append("   ${achievement.description}\n")
                    append("   Progress: ${(achievement.progress * 100).toInt()}% • +${achievement.points} pts\n\n")
                }
            }

            AlertDialog.Builder(requireContext())
                .setTitle("Your Achievements")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun showEditSalaryDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_salary, null)
        val etSalary = dialogView.findViewById<EditText>(R.id.etSalary)

        val currentAmount = currentBudget?.amount ?: 0.0
        etSalary.setText(currentAmount.toInt().toString())

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Monthly Salary")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val salaryText = etSalary.text.toString().trim()
                if (salaryText.isNotEmpty()) {
                    val newSalary = salaryText.toDoubleOrNull()
                    if (newSalary != null && newSalary > 0) {
                        saveSalary(newSalary)
                    } else {
                        Toast.makeText(requireContext(), "Please enter a valid salary amount", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveSalary(newSalary: Double) {
        lifecycleScope.launch {
            val calendar = Calendar.getInstance()
            val month = calendar.get(Calendar.MONTH)
            val year = calendar.get(Calendar.YEAR)

            val minGoal = currentBudget?.minGoal
            val maxGoal = currentBudget?.maxGoal

            val result = withContext(Dispatchers.IO) {
                budgetRepository.saveBudget(newSalary, month, year, minGoal, maxGoal)
            }

            if (result != -1L) {
                loadProfileData()
                Toast.makeText(requireContext(), "Salary updated successfully", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Failed to update salary", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showEditProfileDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_profile, null)
        val etName = dialogView.findViewById<EditText>(R.id.etName)
        val etEmail = dialogView.findViewById<EditText>(R.id.etEmail)

        etName.setText(username)
        val profileEmail = view?.findViewById<TextView>(R.id.profileEmail)?.text.toString()
        etEmail.setText(profileEmail)

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Profile")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newName = etName.text.toString().trim()
                val newEmail = etEmail.text.toString().trim()

                if (newName.isNotEmpty()) {
                    val profileName = view?.findViewById<TextView>(R.id.profileName)
                    profileName?.text = newName
                    username = newName

                    val profileEmailView = view?.findViewById<TextView>(R.id.profileEmail)
                    profileEmailView?.text = newEmail

                    Toast.makeText(requireContext(), "Profile updated successfully", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(requireContext(), "Name cannot be empty", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performLogout() {
        val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("is_logged_in", false).apply()

        NotificationScheduler.cancelDailyReminder(requireContext())

        val intent = Intent(activity, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        Toast.makeText(activity, "Logged out successfully", Toast.LENGTH_SHORT).show()
    }
}