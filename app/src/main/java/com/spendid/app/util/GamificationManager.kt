// com/spendid/app/util/GamificationManager.kt
package com.spendid.app.util

import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.ExpenseRepository
import java.util.Calendar

/**
 * Gamification model
 * ------------------
 *
 * The app operates on a FIXED MONTHLY SALARY supplied during the tutorial,
 * stored in budget.amount. Spending discipline is rewarded; income is not
 * tracked separately.
 *
 * The user-defined goals (set in SetBudgetActivity) are BOTH spending-side:
 *   - minGoal: lower spending target (essentials floor — staying above this
 *              indicates realistic budgeting)
 *   - maxGoal: upper spending cap (the line you do NOT want to cross)
 *
 * Points buckets surfaced in ProfileFragment:
 *   - savingsPoints           % of budget unspent
 *   - streakPoints            days under daily budget allocation
 *   - goalPoints              hitting the spending goals you set
 *   - spendingReductionPoints month-over-month reduction
 */
class GamificationManager(private val context: Context) {

    private val dbHelper = DatabaseHelper.getInstance(context)
    private val budgetRepo = BudgetRepository(dbHelper)
    private val expenseRepo = ExpenseRepository(dbHelper)
    private val userPrefs = UserPreferencesManager(context)

    companion object {
        // % of budget unspent
        const val POINTS_SAVING_10_PERCENT = 100
        const val POINTS_SAVING_25_PERCENT = 250
        const val POINTS_SAVING_50_PERCENT = 500

        // Daily streaks
        const val POINTS_UNDER_BUDGET_DAILY = 10
        const val POINTS_STREAK_7_DAYS = 150
        const val POINTS_STREAK_30_DAYS = 1000

        // Hitting USER-DEFINED spending goals — the centrepiece
        const val POINTS_UNDER_SPENDING_CAP = 400   // expenses <= maxGoal
        const val POINTS_IN_SPENDING_RANGE  = 250   // minGoal <= expenses <= maxGoal

        // Small acknowledgment for picking a goal in the tutorial
        const val POINTS_TUTORIAL_GOAL_PICKED = 50

        // Month-over-month reduction
        const val POINTS_REDUCE_SPENDING_20 = 300
        const val POINTS_REDUCE_SPENDING_50 = 750

        // Tiers
        const val TIER_BRONZE   = "Bronze Saver"
        const val TIER_SILVER   = "Silver Saver"
        const val TIER_GOLD     = "Gold Saver"
        const val TIER_PLATINUM = "Platinum Saver"
        const val TIER_DIAMOND  = "Diamond Saver"

        const val BRONZE_THRESHOLD   = 500
        const val SILVER_THRESHOLD   = 1500
        const val GOLD_THRESHOLD     = 5000
        const val PLATINUM_THRESHOLD = 10000
        const val DIAMOND_THRESHOLD  = 25000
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

    fun calculatePoints(): PointsBreakdown {
        var savingsPoints = 0
        var streakPoints = 0
        var spendingReductionPoints = 0
        var goalPoints = 0
        val achievements = mutableListOf<Achievement>()

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val budget = budgetRepo.getBudget(currentMonth, currentYear)
        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)
        val financialGoal = userPrefs.getFinancialGoal()

        // Tutorial-goal bonus: a flat acknowledgment that the user thought
        // about their financial direction. Kept small so it can't dominate
        // the score and make the "Goal" bucket feel like a freebie.
        goalPoints = when (financialGoal) {
            UserPreferencesManager.GOAL_REACH_GOAL,
            UserPreferencesManager.GOAL_HOUSEHOLD,
            UserPreferencesManager.GOAL_SAVE_MONEY,
            UserPreferencesManager.GOAL_TRACK_SPENDING -> POINTS_TUTORIAL_GOAL_PICKED
            else -> 0
        }

        var percentageSaved = 0.0
        var daysUnderBudget = 0
        var underSpendingCap = false
        var inSpendingRange = false

        if (budget != null && budget.amount > 0) {
            val percentageUsed = (totalExpenses / budget.amount) * 100
            percentageSaved = (100 - percentageUsed).coerceAtLeast(0.0)

            savingsPoints = when {
                percentageSaved >= 50 -> POINTS_SAVING_50_PERCENT
                percentageSaved >= 25 -> POINTS_SAVING_25_PERCENT
                percentageSaved >= 10 -> POINTS_SAVING_10_PERCENT
                else -> 0
            }

            // Month-over-month reduction
            val previousMonth = if (currentMonth == 0) 11 else currentMonth - 1
            val previousYear  = if (currentMonth == 0) currentYear - 1 else currentYear
            val previousExpenses = expenseRepo.getTotalExpensesForMonth(previousMonth, previousYear)

            if (previousExpenses > 0) {
                val reductionPercent = ((previousExpenses - totalExpenses) / previousExpenses) * 100
                spendingReductionPoints = when {
                    reductionPercent >= 50 -> POINTS_REDUCE_SPENDING_50
                    reductionPercent >= 20 -> POINTS_REDUCE_SPENDING_20
                    else -> 0
                }
            }

            // Daily streak
            daysUnderBudget = expenseRepo.getDaysUnderBudget()
            streakPoints = daysUnderBudget * POINTS_UNDER_BUDGET_DAILY
            if (daysUnderBudget >= 30) {
                streakPoints += POINTS_STREAK_30_DAYS
            } else if (daysUnderBudget >= 7) {
                streakPoints += POINTS_STREAK_7_DAYS
            }

            // === Spending-goal awards (the centrepiece) ===
            val minGoal = budget.minGoal ?: 0.0
            val maxGoal = budget.maxGoal ?: 0.0

            if (maxGoal > 0 && totalExpenses <= maxGoal) {
                underSpendingCap = true
                goalPoints += POINTS_UNDER_SPENDING_CAP
            }

            // Sweet spot only makes sense when both targets are set AND
            // sensibly ordered. Bonus on top of the cap reward.
            if (minGoal > 0 && maxGoal > 0 && minGoal < maxGoal &&
                totalExpenses in minGoal..maxGoal
            ) {
                inSpendingRange = true
                goalPoints += POINTS_IN_SPENDING_RANGE
            }
        }

        achievements.addAll(
            buildAchievements(
                percentageSaved = percentageSaved,
                totalExpenses = totalExpenses,
                daysUnderBudget = daysUnderBudget,
                reductionPoints = spendingReductionPoints,
                tutorialGoalPoints = goalPoints, // includes spending-goal awards
                financialGoal = financialGoal,
                minGoal = budget?.minGoal,
                maxGoal = budget?.maxGoal,
                underSpendingCap = underSpendingCap,
                inSpendingRange = inSpendingRange
            )
        )

        val totalPoints = savingsPoints + streakPoints + goalPoints + spendingReductionPoints

        return PointsBreakdown(
            totalPoints = totalPoints,
            savingsPoints = savingsPoints,
            streakPoints = streakPoints,
            goalPoints = goalPoints,
            spendingReductionPoints = spendingReductionPoints,
            tier = calculateTier(totalPoints),
            achievements = achievements
        )
    }

    private fun calculateTier(points: Int): String = when {
        points >= DIAMOND_THRESHOLD   -> TIER_DIAMOND
        points >= PLATINUM_THRESHOLD  -> TIER_PLATINUM
        points >= GOLD_THRESHOLD      -> TIER_GOLD
        points >= SILVER_THRESHOLD    -> TIER_SILVER
        points >= BRONZE_THRESHOLD    -> TIER_BRONZE
        else -> "Beginner Saver"
    }

    private fun buildAchievements(
        percentageSaved: Double,
        totalExpenses: Double,
        daysUnderBudget: Int,
        reductionPoints: Int,
        tutorialGoalPoints: Int,
        financialGoal: String,
        minGoal: Double?,
        maxGoal: Double?,
        underSpendingCap: Boolean,
        inSpendingRange: Boolean
    ): List<Achievement> {
        val out = mutableListOf<Achievement>()

        // --- Percentage-of-budget savings (generic, always present) ---
        out += Achievement(
            id = "save_10",
            title = "Thrifty Spender",
            description = "Keep 10% of your monthly budget unspent",
            icon = "💰",
            points = POINTS_SAVING_10_PERCENT,
            unlocked = percentageSaved >= 10,
            progress = (percentageSaved / 10).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (percentageSaved >= 10) currentDate() else null
        )

        out += Achievement(
            id = "save_25",
            title = "Smart Saver",
            description = "Keep 25% of your monthly budget unspent",
            icon = "💎",
            points = POINTS_SAVING_25_PERCENT,
            unlocked = percentageSaved >= 25,
            progress = (percentageSaved / 25).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (percentageSaved >= 25) currentDate() else null
        )

        out += Achievement(
            id = "save_50",
            title = "Super Saver",
            description = "Keep 50% of your monthly budget unspent",
            icon = "👑",
            points = POINTS_SAVING_50_PERCENT,
            unlocked = percentageSaved >= 50,
            progress = (percentageSaved / 50).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (percentageSaved >= 50) currentDate() else null
        )

        // --- Streaks ---
        out += Achievement(
            id = "streak_7",
            title = "Week Warrior",
            description = "Stay under budget for 7 days",
            icon = "🔥",
            points = POINTS_STREAK_7_DAYS,
            unlocked = daysUnderBudget >= 7,
            progress = (daysUnderBudget / 7.0).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (daysUnderBudget >= 7) currentDate() else null
        )

        out += Achievement(
            id = "streak_30",
            title = "Monthly Master",
            description = "Stay under budget for 30 days",
            icon = "🌟",
            points = POINTS_STREAK_30_DAYS,
            unlocked = daysUnderBudget >= 30,
            progress = (daysUnderBudget / 30.0).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (daysUnderBudget >= 30) currentDate() else null
        )

        // --- Month-over-month reduction ---
        val reductionProgress = when {
            reductionPoints >= POINTS_REDUCE_SPENDING_50 -> 1.0f
            reductionPoints >= POINTS_REDUCE_SPENDING_20 -> 0.5f
            else -> 0.0f
        }

        out += Achievement(
            id = "reduce_spending",
            title = "Budget Optimizer",
            description = "Reduce monthly spending by 20% vs last month",
            icon = "📉",
            points = POINTS_REDUCE_SPENDING_20,
            unlocked = reductionPoints >= POINTS_REDUCE_SPENDING_20,
            progress = reductionProgress,
            dateUnlocked = if (reductionPoints >= POINTS_REDUCE_SPENDING_20) currentDate() else null
        )

        // --- Spending-cap achievement (only if user set maxGoal) ---
        if (maxGoal != null && maxGoal > 0) {
            // Progress: how much of the cap is still "left"
            val progress =
                if (totalExpenses <= 0) 1.0
                else (1.0 - (totalExpenses / maxGoal)).coerceIn(0.0, 1.0)

            out += Achievement(
                id = "under_spending_cap",
                title = "Under Spending Cap",
                description = "Stay under R${"%.0f".format(maxGoal)} in spending this month",
                icon = "🛡️",
                points = POINTS_UNDER_SPENDING_CAP,
                unlocked = underSpendingCap,
                progress = progress.toFloat(),
                dateUnlocked = if (underSpendingCap) currentDate() else null
            )
        }

        // --- Sweet-spot achievement (only if user set BOTH goals) ---
        if (minGoal != null && minGoal > 0 && maxGoal != null && maxGoal > 0 && minGoal < maxGoal) {
            // Progress: how close totalExpenses is to landing inside the range.
            // Outside the band (either above max or below min) returns < 1.0.
            val progress = when {
                totalExpenses in minGoal..maxGoal -> 1.0
                totalExpenses < minGoal && minGoal > 0 -> (totalExpenses / minGoal).coerceIn(0.0, 1.0)
                totalExpenses > maxGoal && totalExpenses > 0 -> (maxGoal / totalExpenses).coerceIn(0.0, 1.0)
                else -> 0.0
            }

            out += Achievement(
                id = "in_spending_range",
                title = "Spending Sweet Spot",
                description = "Keep total spending between R${"%.0f".format(minGoal)} and R${"%.0f".format(maxGoal)}",
                icon = "🎯",
                points = POINTS_IN_SPENDING_RANGE,
                unlocked = inSpendingRange,
                progress = progress.toFloat(),
                dateUnlocked = if (inSpendingRange) currentDate() else null
            )
        }

        // --- Tutorial goal acknowledgment ---
        out += Achievement(
            id = "goal_setter",
            title = when (financialGoal) {
                UserPreferencesManager.GOAL_REACH_GOAL      -> "Goal Crusher"
                UserPreferencesManager.GOAL_HOUSEHOLD       -> "Family CFO"
                UserPreferencesManager.GOAL_SAVE_MONEY      -> "Savings Champion"
                UserPreferencesManager.GOAL_TRACK_SPENDING  -> "Expense Tracker Pro"
                else -> "Goal Setter"
            },
            description = "You picked: $financialGoal",
            icon = "📌",
            points = POINTS_TUTORIAL_GOAL_PICKED,
            unlocked = tutorialGoalPoints >= POINTS_TUTORIAL_GOAL_PICKED,
            progress = if (tutorialGoalPoints >= POINTS_TUTORIAL_GOAL_PICKED) 1.0f else 0.0f,
            dateUnlocked = if (tutorialGoalPoints >= POINTS_TUTORIAL_GOAL_PICKED) currentDate() else null
        )

        return out
    }

    private fun currentDate(): String {
        val c = Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH)
        )
    }
}