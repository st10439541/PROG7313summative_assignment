// com/spendid/app/util/GamificationManager.kt
package com.spendid.app.util

import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.ExpenseRepository
import java.util.Calendar

class GamificationManager(private val context: Context) {

    private val dbHelper = DatabaseHelper(context)
    private val budgetRepo = BudgetRepository(dbHelper)
    private val expenseRepo = ExpenseRepository(dbHelper)
    private val userPrefs = UserPreferencesManager(context)

    companion object {
        const val POINTS_SAVING_10_PERCENT = 100
        const val POINTS_SAVING_25_PERCENT = 250
        const val POINTS_SAVING_50_PERCENT = 500
        const val POINTS_UNDER_BUDGET_DAILY = 10
        const val POINTS_STREAK_7_DAYS = 150
        const val POINTS_STREAK_30_DAYS = 1000
        const val POINTS_GOAL_SAVE_MONEY = 200
        const val POINTS_GOAL_TRACK_SPENDING = 150
        const val POINTS_GOAL_REACH_GOAL = 500
        const val POINTS_GOAL_HOUSEHOLD = 300
        const val POINTS_REDUCE_SPENDING_20 = 300
        const val POINTS_REDUCE_SPENDING_50 = 750

        const val TIER_BRONZE = "Bronze Saver"
        const val TIER_SILVER = "Silver Saver"
        const val TIER_GOLD = "Gold Saver"
        const val TIER_PLATINUM = "Platinum Saver"
        const val TIER_DIAMOND = "Diamond Saver"

        const val BRONZE_THRESHOLD = 500
        const val SILVER_THRESHOLD = 1500
        const val GOLD_THRESHOLD = 5000
        const val PLATINUM_THRESHOLD = 10000
        const val DIAMOND_THRESHOLD = 25000
    }

    data class PointsBreakdown(
        val totalPoints: Int,
        val savingsPoints: Int,
        val streakPoints: Int,
        val goalPoints: Int,
        val spendingReductionPoints: Int,
        val tier: String,
        val achievements: List<Achievement>
    )

    data class Achievement(
        val id: String,
        val title: String,
        val description: String,
        val icon: String,
        val points: Int,
        val unlocked: Boolean,
        val progress: Float,
        val dateUnlocked: String?
    )

    private var goalPoints = 0

    fun calculatePoints(): PointsBreakdown {
        var savingsPoints = 0
        var streakPoints = 0
        var spendingReductionPoints = 0
        val achievements = mutableListOf<Achievement>()

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val budget = budgetRepo.getBudget(currentMonth, currentYear)
        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)

        if (budget != null && budget.amount > 0) {
            val percentageUsed = (totalExpenses / budget.amount) * 100
            val percentageSaved = 100 - percentageUsed

            savingsPoints += when {
                percentageSaved >= 50 -> POINTS_SAVING_50_PERCENT
                percentageSaved >= 25 -> POINTS_SAVING_25_PERCENT
                percentageSaved >= 10 -> POINTS_SAVING_10_PERCENT
                else -> 0
            }

            val previousMonth = if (currentMonth == 0) 11 else currentMonth - 1
            val previousYear = if (currentMonth == 0) currentYear - 1 else currentYear
            val previousExpenses = expenseRepo.getTotalExpensesForMonth(previousMonth, previousYear)

            if (previousExpenses > 0) {
                val reductionPercent = ((previousExpenses - totalExpenses) / previousExpenses) * 100
                spendingReductionPoints += when {
                    reductionPercent >= 50 -> POINTS_REDUCE_SPENDING_50
                    reductionPercent >= 20 -> POINTS_REDUCE_SPENDING_20
                    else -> 0
                }
            }

            val daysUnderBudget = expenseRepo.getDaysUnderBudget()
            streakPoints += daysUnderBudget * POINTS_UNDER_BUDGET_DAILY

            if (daysUnderBudget >= 30) {
                streakPoints += POINTS_STREAK_30_DAYS
            } else if (daysUnderBudget >= 7) {
                streakPoints += POINTS_STREAK_7_DAYS
            }

            val financialGoal = userPrefs.getFinancialGoal()
            goalPoints += when (financialGoal) {
                UserPreferencesManager.GOAL_REACH_GOAL -> POINTS_GOAL_REACH_GOAL
                UserPreferencesManager.GOAL_HOUSEHOLD -> POINTS_GOAL_HOUSEHOLD
                UserPreferencesManager.GOAL_SAVE_MONEY -> POINTS_GOAL_SAVE_MONEY
                UserPreferencesManager.GOAL_TRACK_SPENDING -> POINTS_GOAL_TRACK_SPENDING
                else -> 0
            }

            achievements.addAll(getAchievements(percentageSaved, daysUnderBudget, spendingReductionPoints))
        }

        val totalPoints = savingsPoints + streakPoints + goalPoints + spendingReductionPoints
        val tier = calculateTier(totalPoints)

        return PointsBreakdown(
            totalPoints = totalPoints,
            savingsPoints = savingsPoints,
            streakPoints = streakPoints,
            goalPoints = goalPoints,
            spendingReductionPoints = spendingReductionPoints,
            tier = tier,
            achievements = achievements
        )
    }

    private fun calculateTier(points: Int): String {
        return when {
            points >= DIAMOND_THRESHOLD -> TIER_DIAMOND
            points >= PLATINUM_THRESHOLD -> TIER_PLATINUM
            points >= GOLD_THRESHOLD -> TIER_GOLD
            points >= SILVER_THRESHOLD -> TIER_SILVER
            points >= BRONZE_THRESHOLD -> TIER_BRONZE
            else -> "Beginner Saver"
        }
    }

    private fun getAchievements(
        percentageSaved: Double,
        daysUnderBudget: Int,
        reductionPoints: Int
    ): List<Achievement> {
        val achievements = mutableListOf<Achievement>()

        achievements.add(
            Achievement(
                id = "save_10",
                title = "Thrifty Spender",
                description = "Save 10% of your monthly budget",
                icon = "💰",
                points = POINTS_SAVING_10_PERCENT,
                unlocked = percentageSaved >= 10,
                progress = (percentageSaved / 10).coerceAtMost(1.0).toFloat(),
                dateUnlocked = if (percentageSaved >= 10) getCurrentDate() else null
            )
        )

        achievements.add(
            Achievement(
                id = "save_25",
                title = "Smart Saver",
                description = "Save 25% of your monthly budget",
                icon = "💎",
                points = POINTS_SAVING_25_PERCENT,
                unlocked = percentageSaved >= 25,
                progress = (percentageSaved / 25).coerceAtMost(1.0).toFloat(),
                dateUnlocked = if (percentageSaved >= 25) getCurrentDate() else null
            )
        )

        achievements.add(
            Achievement(
                id = "save_50",
                title = "Super Saver",
                description = "Save 50% of your monthly budget",
                icon = "👑",
                points = POINTS_SAVING_50_PERCENT,
                unlocked = percentageSaved >= 50,
                progress = (percentageSaved / 50).coerceAtMost(1.0).toFloat(),
                dateUnlocked = if (percentageSaved >= 50) getCurrentDate() else null
            )
        )

        achievements.add(
            Achievement(
                id = "streak_7",
                title = "Week Warrior",
                description = "Stay under budget for 7 days",
                icon = "🔥",
                points = POINTS_STREAK_7_DAYS,
                unlocked = daysUnderBudget >= 7,
                progress = (daysUnderBudget / 7.0).coerceAtMost(1.0).toFloat(),
                dateUnlocked = if (daysUnderBudget >= 7) getCurrentDate() else null
            )
        )

        achievements.add(
            Achievement(
                id = "streak_30",
                title = "Monthly Master",
                description = "Stay under budget for 30 days",
                icon = "🌟",
                points = POINTS_STREAK_30_DAYS,
                unlocked = daysUnderBudget >= 30,
                progress = (daysUnderBudget / 30.0).coerceAtMost(1.0).toFloat(),
                dateUnlocked = if (daysUnderBudget >= 30) getCurrentDate() else null
            )
        )

        val reductionProgress = if (reductionPoints >= POINTS_REDUCE_SPENDING_50) 1.0f
        else if (reductionPoints >= POINTS_REDUCE_SPENDING_20) 0.5f
        else 0.0f

        achievements.add(
            Achievement(
                id = "reduce_spending",
                title = "Budget Optimizer",
                description = "Reduce monthly spending by 20%",
                icon = "📉",
                points = POINTS_REDUCE_SPENDING_20,
                unlocked = reductionPoints >= POINTS_REDUCE_SPENDING_20,
                progress = reductionProgress,
                dateUnlocked = if (reductionPoints >= POINTS_REDUCE_SPENDING_20) getCurrentDate() else null
            )
        )

        val goal = userPrefs.getFinancialGoal()
        achievements.add(
            Achievement(
                id = "goal_setter",
                title = when (goal) {
                    UserPreferencesManager.GOAL_REACH_GOAL -> "Goal Crusher"
                    UserPreferencesManager.GOAL_HOUSEHOLD -> "Family CFO"
                    UserPreferencesManager.GOAL_SAVE_MONEY -> "Savings Champion"
                    UserPreferencesManager.GOAL_TRACK_SPENDING -> "Expense Tracker Pro"
                    else -> "Goal Setter"
                },
                description = "Set and work toward: $goal",
                icon = "🎯",
                points = goalPoints,
                unlocked = true,
                progress = 1.0f,
                dateUnlocked = getCurrentDate()
            )
        )

        return achievements
    }

    private fun getCurrentDate(): String {
        val calendar = Calendar.getInstance()
        return String.format(
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }
}