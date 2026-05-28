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
 * The app operates on a FIXED MONTHLY SALARY supplied during the tutorial
 * (stored in budget.amount). minGoal/maxGoal are user-defined SPENDING
 * targets set in SetBudgetActivity.
 *
 * Achievements are evaluated against the PROJECTED end-of-month outcome
 * based on current spending pace, gated by a minimum number of days of
 * data. Without this gate, a user on day 1 with R0 spent would
 * automatically unlock every "savings" achievement instantly, which is
 * what the previous version did and what felt wrong.
 *
 *   projectionFactor   = daysInMonth / dayOfMonth
 *   projectedSpend     = currentSpend * projectionFactor
 *   projectedSavedPct  = 100 - (projectedSpend / budget.amount) * 100
 *
 * Achievements lock until dayOfMonth >= MIN_DAYS_FOR_PROJECTION (7).
 */
class GamificationManager(private val context: Context) {

    private val dbHelper = DatabaseHelper.getInstance(context)
    private val budgetRepo = BudgetRepository(dbHelper)
    private val expenseRepo = ExpenseRepository(dbHelper)
    private val userPrefs = UserPreferencesManager(context)

    companion object {
        /** Days into the month before any % / cap achievement can unlock. */
        const val MIN_DAYS_FOR_PROJECTION = 7

        // % of budget projected unspent at end of month
        const val POINTS_SAVING_10_PERCENT = 100
        const val POINTS_SAVING_25_PERCENT = 250
        const val POINTS_SAVING_50_PERCENT = 500

        // Daily streak (existing semantics — count of days under daily budget)
        const val POINTS_UNDER_BUDGET_DAILY = 10
        const val POINTS_STREAK_7_DAYS = 150
        const val POINTS_STREAK_30_DAYS = 1000

        // User-defined spending goals
        const val POINTS_UNDER_SPENDING_CAP = 400
        const val POINTS_IN_SPENDING_RANGE  = 250

        const val POINTS_TUTORIAL_GOAL_PICKED = 50

        const val POINTS_REDUCE_SPENDING_20 = 300
        const val POINTS_REDUCE_SPENDING_50 = 750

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

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)
        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val haveEnoughData = dayOfMonth >= MIN_DAYS_FOR_PROJECTION

        val budget = budgetRepo.getBudget(currentMonth, currentYear)
        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)
        val financialGoal = userPrefs.getFinancialGoal()

        // Tutorial goal selection is acknowledged regardless of time/data.
        goalPoints = when (financialGoal) {
            UserPreferencesManager.GOAL_REACH_GOAL,
            UserPreferencesManager.GOAL_HOUSEHOLD,
            UserPreferencesManager.GOAL_SAVE_MONEY,
            UserPreferencesManager.GOAL_TRACK_SPENDING -> POINTS_TUTORIAL_GOAL_PICKED
            else -> 0
        }

        // Projection-based metrics
        val projectionFactor =
            if (dayOfMonth > 0) daysInMonth.toDouble() / dayOfMonth.toDouble() else 1.0
        val projectedSpend = totalExpenses * projectionFactor

        var currentSavedPct = 0.0     // for progress display
        var projectedSavedPct = 0.0   // for unlock decisions
        var daysUnderBudget = 0
        var underCapUnlocked = false
        var inRangeUnlocked = false

        if (budget != null && budget.amount > 0) {
            currentSavedPct = (100 - (totalExpenses / budget.amount) * 100).coerceAtLeast(0.0)
            projectedSavedPct = (100 - (projectedSpend / budget.amount) * 100).coerceAtLeast(0.0)

            // % savings — projection-gated
            if (haveEnoughData) {
                savingsPoints = when {
                    projectedSavedPct >= 50 -> POINTS_SAVING_50_PERCENT
                    projectedSavedPct >= 25 -> POINTS_SAVING_25_PERCENT
                    projectedSavedPct >= 10 -> POINTS_SAVING_10_PERCENT
                    else -> 0
                }
            }

            // Month-over-month reduction (no time gate — it's already retrospective)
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

            // Daily streak — already inherently time-aware
            daysUnderBudget = expenseRepo.getDaysUnderBudget()
            streakPoints = daysUnderBudget * POINTS_UNDER_BUDGET_DAILY
            if (daysUnderBudget >= 30) {
                streakPoints += POINTS_STREAK_30_DAYS
            } else if (daysUnderBudget >= 7) {
                streakPoints += POINTS_STREAK_7_DAYS
            }

            // Spending-cap goals — projection-gated
            val minGoal = budget.minGoal ?: 0.0
            val maxGoal = budget.maxGoal ?: 0.0

            if (haveEnoughData && maxGoal > 0 && projectedSpend <= maxGoal) {
                underCapUnlocked = true
                goalPoints += POINTS_UNDER_SPENDING_CAP
            }
            if (haveEnoughData && minGoal > 0 && maxGoal > 0 && minGoal < maxGoal &&
                projectedSpend in minGoal..maxGoal
            ) {
                inRangeUnlocked = true
                goalPoints += POINTS_IN_SPENDING_RANGE
            }
        }

        val achievements = buildAchievements(
            haveEnoughData = haveEnoughData,
            dayOfMonth = dayOfMonth,
            currentSavedPct = currentSavedPct,
            projectedSavedPct = projectedSavedPct,
            projectedSpend = projectedSpend,
            daysUnderBudget = daysUnderBudget,
            reductionPoints = spendingReductionPoints,
            tutorialGoalPoints = goalPoints,
            financialGoal = financialGoal,
            minGoal = budget?.minGoal,
            maxGoal = budget?.maxGoal,
            underCapUnlocked = underCapUnlocked,
            inRangeUnlocked = inRangeUnlocked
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
        haveEnoughData: Boolean,
        dayOfMonth: Int,
        currentSavedPct: Double,
        projectedSavedPct: Double,
        projectedSpend: Double,
        daysUnderBudget: Int,
        reductionPoints: Int,
        tutorialGoalPoints: Int,
        financialGoal: String,
        minGoal: Double?,
        maxGoal: Double?,
        underCapUnlocked: Boolean,
        inRangeUnlocked: Boolean
    ): List<Achievement> {
        val out = mutableListOf<Achievement>()

        // While gated, show a one-line hint inside the description rather
        // than a separate empty card. Description is still clear.
        val pendingHint = if (!haveEnoughData)
            " — log more activity ($dayOfMonth/$MIN_DAYS_FOR_PROJECTION days)" else ""

        // --- % savings (projection-gated) ---
        listOf(
            Triple("save_10", "Thrifty Spender", 10),
            Triple("save_25", "Smart Saver", 25),
            Triple("save_50", "Super Saver", 50)
        ).forEachIndexed { idx, (id, title, threshold) ->
            val unlocked = haveEnoughData && projectedSavedPct >= threshold
            // Progress reflects projection when available, current actual otherwise,
            // so users see something move when they spend or don't spend.
            val basePct = if (haveEnoughData) projectedSavedPct else currentSavedPct
            val progress = (basePct / threshold).coerceIn(0.0, 1.0).toFloat()
            val points = when (idx) {
                0 -> POINTS_SAVING_10_PERCENT
                1 -> POINTS_SAVING_25_PERCENT
                else -> POINTS_SAVING_50_PERCENT
            }
            val icon = when (idx) { 0 -> "💰"; 1 -> "💎"; else -> "👑" }
            out += Achievement(
                id = id,
                title = title,
                description = "End the month with $threshold% of your budget unspent$pendingHint",
                icon = icon,
                points = points,
                unlocked = unlocked,
                progress = progress,
                dateUnlocked = if (unlocked) currentDate() else null
            )
        }

        // --- Streaks ---
        out += Achievement(
            id = "streak_7",
            title = "Week Warrior",
            description = "Stay under your daily budget on 7 days this month",
            icon = "🔥",
            points = POINTS_STREAK_7_DAYS,
            unlocked = daysUnderBudget >= 7,
            progress = (daysUnderBudget / 7.0).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (daysUnderBudget >= 7) currentDate() else null
        )
        out += Achievement(
            id = "streak_30",
            title = "Monthly Master",
            description = "Stay under your daily budget on 30 days this month",
            icon = "🌟",
            points = POINTS_STREAK_30_DAYS,
            unlocked = daysUnderBudget >= 30,
            progress = (daysUnderBudget / 30.0).coerceIn(0.0, 1.0).toFloat(),
            dateUnlocked = if (daysUnderBudget >= 30) currentDate() else null
        )

        // --- Reduction (vs previous month) ---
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

        // --- Under Spending Cap (only when maxGoal set, projection-gated) ---
        if (maxGoal != null && maxGoal > 0) {
            val basis = if (haveEnoughData) projectedSpend else 0.0
            // Progress = how much of the cap remains based on projection.
            val progress =
                if (basis <= 0) 1.0
                else (1.0 - (basis / maxGoal)).coerceIn(0.0, 1.0)
            out += Achievement(
                id = "under_spending_cap",
                title = "Under Spending Cap",
                description = "Project end-of-month spending under R${"%.0f".format(maxGoal)}$pendingHint",
                icon = "🛡️",
                points = POINTS_UNDER_SPENDING_CAP,
                unlocked = underCapUnlocked,
                progress = progress.toFloat(),
                dateUnlocked = if (underCapUnlocked) currentDate() else null
            )
        }

        // --- Sweet Spot (both goals set, projection-gated) ---
        if (minGoal != null && minGoal > 0 && maxGoal != null && maxGoal > 0 && minGoal < maxGoal) {
            val basis = if (haveEnoughData) projectedSpend else 0.0
            val progress = when {
                basis in minGoal..maxGoal -> 1.0
                basis < minGoal && minGoal > 0 -> (basis / minGoal).coerceIn(0.0, 1.0)
                basis > maxGoal && basis > 0 -> (maxGoal / basis).coerceIn(0.0, 1.0)
                else -> 0.0
            }
            out += Achievement(
                id = "in_spending_range",
                title = "Spending Sweet Spot",
                description = "Project end-of-month spending between R${"%.0f".format(minGoal)} and R${"%.0f".format(maxGoal)}$pendingHint",
                icon = "🎯",
                points = POINTS_IN_SPENDING_RANGE,
                unlocked = inRangeUnlocked,
                progress = progress.toFloat(),
                dateUnlocked = if (inRangeUnlocked) currentDate() else null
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