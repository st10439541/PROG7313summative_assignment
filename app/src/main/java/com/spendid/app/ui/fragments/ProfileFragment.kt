package com.spendid.app.ui.fragments

import android.app.AlertDialog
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
import com.google.firebase.auth.FirebaseAuth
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

class ProfileFragment : Fragment() {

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
    private lateinit var userPrefs: UserPreferencesManager
    private lateinit var userRepository: UserRepository

    private lateinit var achievementsAdapter: AchievementsAdapter
    private var currentBudget: Budget? = null

    companion object {
        // Kept for source-level compat with old callers — argument is ignored.
        // Display name is read from UserPreferencesManager.
        fun newInstance(username: String): ProfileFragment {
            val fragment = ProfileFragment()
            fragment.arguments = Bundle().apply { putString("USERNAME", username) }
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context = requireContext()
        val dbHelper = DatabaseHelper.getInstance(context)
        budgetRepository = BudgetRepository(dbHelper, context)
        userRepository = UserRepository(dbHelper)
        gamificationManager = GamificationManager(context)
        userPrefs = UserPreferencesManager(context)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.activity_profile, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initializeViews(view)
        setupRecyclerView()
        setupClickListeners(view)
        loadProfileData()
    }

    override fun onResume() {
        super.onResume()
        loadProfileData()
    }

    private fun initializeViews(view: View) {
        // Hide the email row entirely — the app never collects an email
        // address, so showing a fabricated one is misleading.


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
        // Disabling nested scrolling is important if rvAchievements lives
        // inside a NestedScrollView — without this, the inner list can fail
        // to lay out items and appear empty.
        rvAchievements.layoutManager = LinearLayoutManager(context)
        rvAchievements.isNestedScrollingEnabled = false
        achievementsAdapter = AchievementsAdapter(emptyList())
        rvAchievements.adapter = achievementsAdapter
    }

    private fun loadProfileData() {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val budget = budgetRepository.getCurrentBudget()
                val notificationsEnabled =
                    userPrefs.areBudgetAlertsEnabled() ||
                            userPrefs.isDailyReminderEnabled() ||
                            userPrefs.areBadgeNotificationsEnabled()
                val pointsBreakdown = gamificationManager.calculatePoints()
                val displayName = userPrefs.getDisplayName()
                listOf(budget, notificationsEnabled, pointsBreakdown, displayName)
            }

            if (!isAdded || view == null) return@launch

            @Suppress("UNCHECKED_CAST")
            val budget = result[0] as? Budget
            val notificationsEnabled = result[1] as Boolean
            val pointsBreakdown = result[2] as GamificationManager.PointsBreakdown
            val displayName = result[3] as String

            currentBudget = budget

            view?.findViewById<TextView>(R.id.profileName)?.text = displayName

            val salaryAmount = budget?.amount ?: 0.0
            val formatter = NumberFormat.getCurrencyInstance(Locale("en", "ZA"))
            formatter.currency = Currency.getInstance("ZAR")
            tvSalary.text = formatter.format(salaryAmount)

            tvTotalPoints.text = "⭐ ${pointsBreakdown.totalPoints}"
            tvPointsTier.text = pointsBreakdown.tier
            tvSavingsPoints.text = pointsBreakdown.savingsPoints.toString()
            tvStreakPoints.text = pointsBreakdown.streakPoints.toString()
            tvGoalPoints.text = pointsBreakdown.goalPoints.toString()
            tvReductionPoints.text = pointsBreakdown.spendingReductionPoints.toString()

            // Update the existing adapter in place rather than swapping it out,
            // so the RecyclerView keeps its scroll state and animations.
            achievementsAdapter = AchievementsAdapter(pointsBreakdown.achievements)
            rvAchievements.adapter = achievementsAdapter

            // Detach the listener while setting checked to avoid an infinite
            // load → set → callback → load loop.
            switchMasterNotifications.setOnCheckedChangeListener(null)
            switchMasterNotifications.isChecked = notificationsEnabled
            switchMasterNotifications.setOnCheckedChangeListener { _, isChecked ->
                toggleAllNotifications(isChecked)
            }
        }
    }

    private fun setupClickListeners(view: View) {
        view.findViewById<LinearLayout>(R.id.salaryRow)?.setOnClickListener { showEditSalaryDialog() }
        view.findViewById<LinearLayout>(R.id.btnEditProfile)?.setOnClickListener { showEditProfileDialog() }
        view.findViewById<LinearLayout>(R.id.btnAchievements)?.setOnClickListener { showAchievementsDetailDialog() }
        view.findViewById<MaterialButton>(R.id.btnLogout)?.setOnClickListener { performLogout() }
    }

    private fun toggleAllNotifications(enabled: Boolean) {
        if (userPrefs.getCurrentUserId() == -1) return

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                userPrefs.setBudgetAlertsEnabled(enabled)
                userPrefs.setDailyReminderEnabled(enabled)
                userPrefs.setBadgeNotificationsEnabled(enabled)
            }

            if (enabled) NotificationScheduler.scheduleDailyReminder(requireContext())
            else NotificationScheduler.cancelDailyReminder(requireContext())

            if (!isAdded) return@launch
            val message = if (enabled) "All notifications enabled" else "All notifications disabled"
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAchievementsDetailDialog() {
        lifecycleScope.launch {
            val breakdown = withContext(Dispatchers.IO) { gamificationManager.calculatePoints() }
            if (!isAdded) return@launch

            val achievements = breakdown.achievements
            val unlocked = achievements.count { it.unlocked }
            val message = buildString {
                append("Achievements: $unlocked/${achievements.size} unlocked\n")
                append("Total Points: ${breakdown.totalPoints} ⭐\n")
                append("Tier: ${breakdown.tier}\n\n")
                achievements.forEach { a ->
                    val status = if (a.unlocked) "✅" else "🔒"
                    append("$status ${a.icon} ${a.title}\n")
                    append("   ${a.description}\n")
                    append("   Progress: ${(a.progress * 100).toInt()}% • +${a.points} pts\n\n")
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
        etSalary.setText(((currentBudget?.amount ?: 0.0).toInt()).toString())

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Monthly Salary")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newSalary = etSalary.text.toString().trim().toDoubleOrNull()
                if (newSalary != null && newSalary > 0) saveSalary(newSalary)
                else Toast.makeText(requireContext(), "Please enter a valid salary amount", Toast.LENGTH_SHORT).show()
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
            if (!isAdded) return@launch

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

        // Hide the email field — we never collect an email and saving a
        // value here would be a lie. The XML element stays for layout
        // compatibility but is invisible.
        dialogView.findViewById<EditText>(R.id.etEmail)?.visibility = View.GONE

        etName.setText(userPrefs.getDisplayName())

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Profile")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newName = etName.text.toString().trim()
                if (newName.isEmpty()) {
                    Toast.makeText(requireContext(), "Name cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) { userPrefs.setDisplayName(newName) }
                    if (!isAdded) return@launch
                    loadProfileData()
                    Toast.makeText(requireContext(), "Profile updated successfully", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performLogout() {
        FirebaseAuth.getInstance().signOut()
        userPrefs.setLoggedIn(false)
        userPrefs.setCurrentUserId(-1)

        NotificationScheduler.cancelDailyReminder(requireContext())

        val intent = Intent(activity, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        Toast.makeText(activity, "Logged out successfully", Toast.LENGTH_SHORT).show()
    }
}