// com/spendid/app/util/GamificationManager.kt
package com.spendid.app.util

import android.content.ContentValues
import android.content.Context
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.ExpenseRepository
import java.util.Calendar

/**
 * Gamification system with tier progression and achievements
 *
 * The app operates on a FIXED MONTHLY SALARY supplied during the tutorial
 * (stored in budget.amount). minGoal/maxGoal are user-defined SPENDING
 * targets set in SetBudgetActivity.
 *
 * Achievements are evaluated against the PROJECTED end-of-month outcome
 * based on current spending pace, gated by a minimum number of days of
 * data. Without this gate, a user on day 1 with R0 spent would
 * automatically unlock every "savings" achievement instantly.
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
        const val POINTS_IN_SPENDING_RANGE = 250

        const val POINTS_TUTORIAL_GOAL_PICKED = 50

        const val POINTS_REDUCE_SPENDING_20 = 300
        const val POINTS_REDUCE_SPENDING_50 = 750

        // Quick win bonuses
        const val POINTS_EARLY_BIRD = 5
        const val POINTS_WEEKEND_WARRIOR = 25
        const val POINTS_RECEIPT_MASTER = 15
        const val POINTS_NO_SPEND_DAY = 10
        const val POINTS_WEEKLY_REVIEW = 20

        // Tier thresholds (cumulative lifetime points)
        const val TIER_BRONZE_THRESHOLD = 500
        const val TIER_SILVER_THRESHOLD = 1500
        const val TIER_GOLD_THRESHOLD = 5000
        const val TIER_PLATINUM_THRESHOLD = 10000
        const val TIER_DIAMOND_THRESHOLD = 25000
        const val TIER_MASTER_THRESHOLD = 50000
        const val TIER_LEGEND_THRESHOLD = 100000

        // Tier names
        const val TIER_BEGINNER = "Beginner Saver"
        const val TIER_BRONZE = "Bronze Saver"
        const val TIER_SILVER = "Silver Saver"
        const val TIER_GOLD = "Gold Saver"
        const val TIER_PLATINUM = "Platinum Saver"
        const val TIER_DIAMOND = "Diamond Saver"
        const val TIER_MASTER = "Master Saver"
        const val TIER_LEGEND = "Legend Saver"
    }

    // Tier-specific perks
    data class TierPerks(
        val pointMultiplier: Double,
        val customIconPack: Boolean,
        val advancedReports: Boolean,
        val exportData: Boolean,
        val badgeBorder: String,
        val notificationPriority: Int,
        val colorHex: String
    )

    data class PointsBreakdown(
        val totalPoints: Int,
        val lifetimePoints: Int,
        val currentMonthPoints: Int,
        val savingsPoints: Int,
        val streakPoints: Int,
        val goalPoints: Int,
        val spendingReductionPoints: Int,
        val quickWinPoints: Int,
        val tier: String,
        val tierPerks: TierPerks,
        val tierProgress: TierProgress,
        val achievements: List<Achievement>,
        val monthlyPointsHistory: List<MonthlyPoints>
    )

    data class TierProgress(
        val currentTier: String,
        val nextTier: String?,
        val pointsToNextTier: Int,
        val pointsInCurrentTier: Int,
        val progressPercent: Int,
        val nextTierPerks: TierPerks?
    )

    data class MonthlyPoints(
        val year: Int,
        val month: Int,
        val points: Int,
        val tier: String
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

    private val tierPerksMap = mapOf(
        TIER_BEGINNER to TierPerks(
            pointMultiplier = 1.0,
            customIconPack = false,
            advancedReports = false,
            exportData = false,
            badgeBorder = "beginner",
            notificationPriority = 1,
            colorHex = "#9E9E9E"
        ),
        TIER_BRONZE to TierPerks(
            pointMultiplier = 1.0,
            customIconPack = false,
            advancedReports = false,
            exportData = false,
            badgeBorder = "bronze",
            notificationPriority = 1,
            colorHex = "#CD7F32"
        ),
        TIER_SILVER to TierPerks(
            pointMultiplier = 1.1,
            customIconPack = false,
            advancedReports = false,
            exportData = false,
            badgeBorder = "silver",
            notificationPriority = 2,
            colorHex = "#C0C0C0"
        ),
        TIER_GOLD to TierPerks(
            pointMultiplier = 1.2,
            customIconPack = true,
            advancedReports = false,
            exportData = false,
            badgeBorder = "gold",
            notificationPriority = 3,
            colorHex = "#FFD700"
        ),
        TIER_PLATINUM to TierPerks(
            pointMultiplier = 1.3,
            customIconPack = true,
            advancedReports = true,
            exportData = false,
            badgeBorder = "platinum",
            notificationPriority = 4,
            colorHex = "#E5E4E2"
        ),
        TIER_DIAMOND to TierPerks(
            pointMultiplier = 1.5,
            customIconPack = true,
            advancedReports = true,
            exportData = true,
            badgeBorder = "diamond",
            notificationPriority = 5,
            colorHex = "#B9F2FF"
        ),
        TIER_MASTER to TierPerks(
            pointMultiplier = 2.0,
            customIconPack = true,
            advancedReports = true,
            exportData = true,
            badgeBorder = "master",
            notificationPriority = 5,
            colorHex = "#FF6B6B"
        ),
        TIER_LEGEND to TierPerks(
            pointMultiplier = 2.5,
            customIconPack = true,
            advancedReports = true,
            exportData = true,
            badgeBorder = "legend",
            notificationPriority = 5,
            colorHex = "#FFD700"
        )
    )

    /**
     * Main entry point - calculates all points, achievements, and tier progress
     */
    fun calculatePoints(): PointsBreakdown {
        var savingsPoints = 0
        var streakPoints = 0
        var spendingReductionPoints = 0
        var goalPoints = 0
        var quickWinPoints = 0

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

        // Quick wins - real-time micro-rewards
        quickWinPoints += calculateEarlyBirdPoints()
        quickWinPoints += calculateWeekendWarriorPoints(calendar)
        quickWinPoints += calculateReceiptMasterPoints()
        quickWinPoints += calculateNoSpendDayPoints()
        quickWinPoints += calculateWeeklyReviewPoints()

        // Projection-based metrics
        val projectionFactor = if (dayOfMonth > 0) daysInMonth.toDouble() / dayOfMonth.toDouble() else 1.0
        val projectedSpend = totalExpenses * projectionFactor

        var currentSavedPct = 0.0
        var projectedSavedPct = 0.0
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
            val previousYear = if (currentMonth == 0) currentYear - 1 else currentYear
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

        // Calculate current month points
        val currentMonthPoints = savingsPoints + streakPoints + goalPoints + spendingReductionPoints + quickWinPoints

        // Get LIFETIME points from database
        val lifetimePoints = getLifetimePoints()

        // Get previous tier for notification purposes
        val previousTier = calculateTier(lifetimePoints)

        // Apply tier multiplier to current month points
        val currentTier = calculateTier(lifetimePoints + currentMonthPoints)
        val multiplier = tierPerksMap[currentTier]?.pointMultiplier ?: 1.0
        val multipliedMonthPoints = (currentMonthPoints * multiplier).toInt()
        val totalPoints = lifetimePoints + multipliedMonthPoints

        // Save this month's points to history (only if not already saved this month)
        if (!isPointsSavedForCurrentMonth()) {
            saveMonthlyPoints(multipliedMonthPoints, currentTier)

            // Send tier upgrade notification if tier changed
            if (previousTier != currentTier) {
                sendTierUpgradeNotification(previousTier, currentTier)
            }
        }

        // Calculate tier progress
        val tierProgress = calculateTierProgress(totalPoints, currentTier)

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
            inRangeUnlocked = inRangeUnlocked,
            quickWinPoints = quickWinPoints
        )

        return PointsBreakdown(
            totalPoints = totalPoints,
            lifetimePoints = lifetimePoints,
            currentMonthPoints = multipliedMonthPoints,
            savingsPoints = savingsPoints,
            streakPoints = streakPoints,
            goalPoints = goalPoints,
            spendingReductionPoints = spendingReductionPoints,
            quickWinPoints = quickWinPoints,
            tier = currentTier,
            tierPerks = tierPerksMap[currentTier]!!,
            tierProgress = tierProgress,
            achievements = achievements,
            monthlyPointsHistory = getMonthlyPointsHistory()
        )
    }

    // ==================== QUICK WIN CALCULATIONS ====================

    private fun calculateEarlyBirdPoints(): Int {
        // First expense of the day bonus (tracked in SharedPreferences)
        val lastExpenseDate = userPrefs.getLastExpenseDate()
        val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)

        return if (lastExpenseDate != today && hasLoggedExpenseToday()) {
            userPrefs. setLastExpenseDate(today)
            POINTS_EARLY_BIRD
        } else 0
    }

    private fun calculateWeekendWarriorPoints(calendar: Calendar): Int {
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY

        if (!isWeekend) return 0

        // Check if no expenses on both weekend days
        val saturdayNoSpend = checkNoSpendDay(calendar, Calendar.SATURDAY)
        val sundayNoSpend = checkNoSpendDay(calendar, Calendar.SUNDAY)

        return if (saturdayNoSpend && sundayNoSpend) POINTS_WEEKEND_WARRIOR else 0
    }

    private fun calculateReceiptMasterPoints(): Int {
        val receiptCount = getReceiptCountForMonth()
        return if (receiptCount >= 5) POINTS_RECEIPT_MASTER else 0
    }

    private fun calculateNoSpendDayPoints(): Int {
        val today = Calendar.getInstance()
        if (checkNoSpendDay(today, today.get(Calendar.DAY_OF_WEEK))) {
            val noSpendCount = userPrefs.getNoSpendDaysCount() + 1
            userPrefs.setNoSpendDaysCount(noSpendCount)
            // Max 3 no-spend days per week for points
            return if (noSpendCount <= 3) POINTS_NO_SPEND_DAY else 0
        }
        return 0
    }

    private fun calculateWeeklyReviewPoints(): Int {
        val lastReviewDate = userPrefs.getLastWeeklyReviewDate()
        val calendar = Calendar.getInstance()
        val currentWeek = calendar.get(Calendar.WEEK_OF_YEAR)

        return if (lastReviewDate != currentWeek && calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            userPrefs.setLastWeeklyReviewDate(currentWeek)
            POINTS_WEEKLY_REVIEW
        } else 0
    }

    // ==================== TIER CALCULATIONS ====================

    private fun calculateTier(totalPoints: Int): String = when {
        totalPoints >= TIER_LEGEND_THRESHOLD -> TIER_LEGEND
        totalPoints >= TIER_MASTER_THRESHOLD -> TIER_MASTER
        totalPoints >= TIER_DIAMOND_THRESHOLD -> TIER_DIAMOND
        totalPoints >= TIER_PLATINUM_THRESHOLD -> TIER_PLATINUM
        totalPoints >= TIER_GOLD_THRESHOLD -> TIER_GOLD
        totalPoints >= TIER_SILVER_THRESHOLD -> TIER_SILVER
        totalPoints >= TIER_BRONZE_THRESHOLD -> TIER_BRONZE
        else -> TIER_BEGINNER
    }

    private fun calculateTierProgress(totalPoints: Int, currentTier: String): TierProgress {
        val thresholds = listOf(
            TIER_BRONZE to TIER_BRONZE_THRESHOLD,
            TIER_SILVER to TIER_SILVER_THRESHOLD,
            TIER_GOLD to TIER_GOLD_THRESHOLD,
            TIER_PLATINUM to TIER_PLATINUM_THRESHOLD,
            TIER_DIAMOND to TIER_DIAMOND_THRESHOLD,
            TIER_MASTER to TIER_MASTER_THRESHOLD,
            TIER_LEGEND to TIER_LEGEND_THRESHOLD
        )

        val currentIndex = thresholds.indexOfFirst { it.first == currentTier }

        if (currentIndex == -1) {
            // Beginner tier (below bronze)
            val nextTier = thresholds.firstOrNull()
            return if (nextTier != null) {
                TierProgress(
                    currentTier = TIER_BEGINNER,
                    nextTier = nextTier.first,
                    pointsToNextTier = nextTier.second - totalPoints,
                    pointsInCurrentTier = totalPoints,
                    progressPercent = ((totalPoints.toFloat() / nextTier.second) * 100).toInt().coerceIn(0, 100),
                    nextTierPerks = tierPerksMap[nextTier.first]
                )
            } else {
                TierProgress(TIER_BEGINNER, null, 0, totalPoints, 100, null)
            }
        }

        val nextTier = thresholds.getOrNull(currentIndex + 1)

        if (nextTier == null) {
            return TierProgress(
                currentTier = currentTier,
                nextTier = null,
                pointsToNextTier = 0,
                pointsInCurrentTier = totalPoints - thresholds[currentIndex].second,
                progressPercent = 100,
                nextTierPerks = null
            )
        }

        val currentThreshold = thresholds[currentIndex].second
        val nextThreshold = nextTier.second
        val pointsInCurrentTier = totalPoints - currentThreshold
        val pointsNeeded = nextThreshold - currentThreshold
        val progressPercent = ((pointsInCurrentTier.toFloat() / pointsNeeded) * 100).toInt().coerceIn(0, 100)

        return TierProgress(
            currentTier = currentTier,
            nextTier = nextTier.first,
            pointsToNextTier = pointsNeeded - pointsInCurrentTier,
            pointsInCurrentTier = pointsInCurrentTier,
            progressPercent = progressPercent,
            nextTierPerks = tierPerksMap[nextTier.first]
        )
    }

    // ==================== DATABASE OPERATIONS ====================

    private fun getLifetimePoints(): Int {
        val db = dbHelper.readableDatabase
        val userId = userPrefs.getCurrentUserId()
        if (userId == -1) return 0

        val cursor = db.rawQuery(
            """
            SELECT SUM(${DatabaseHelper.COL_POINTS_EARNED}) as total
            FROM ${DatabaseHelper.TABLE_POINTS_HISTORY}
            WHERE ${DatabaseHelper.COL_USER_ID} = ?
            """.trimIndent(),
            arrayOf(userId.toString())
        )

        return cursor.use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    private fun saveMonthlyPoints(points: Int, tier: String) {
        val db = dbHelper.writableDatabase
        val userId = userPrefs.getCurrentUserId()
        if (userId == -1) return

        val calendar = Calendar.getInstance()
        val contentValues = ContentValues().apply {
            put(DatabaseHelper.COL_USER_ID, userId)
            put(DatabaseHelper.COL_POINTS_EARNED, points)
            put(DatabaseHelper.COL_TIER, tier)
            put(DatabaseHelper.COL_MONTH, calendar.get(Calendar.MONTH))
            put(DatabaseHelper.COL_YEAR, calendar.get(Calendar.YEAR))
            put(DatabaseHelper.COL_DATE_EARNED, System.currentTimeMillis())
        }

        db.insert(DatabaseHelper.TABLE_POINTS_HISTORY, null, contentValues)
    }

    private fun isPointsSavedForCurrentMonth(): Boolean {
        val db = dbHelper.readableDatabase
        val userId = userPrefs.getCurrentUserId()
        if (userId == -1) return false

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val cursor = db.rawQuery(
            """
            SELECT COUNT(*) FROM ${DatabaseHelper.TABLE_POINTS_HISTORY}
            WHERE ${DatabaseHelper.COL_USER_ID} = ?
            AND ${DatabaseHelper.COL_MONTH} = ?
            AND ${DatabaseHelper.COL_YEAR} = ?
            """.trimIndent(),
            arrayOf(userId.toString(), currentMonth.toString(), currentYear.toString())
        )

        return cursor.use {
            if (it.moveToFirst()) it.getInt(0) > 0 else false
        }
    }

    private fun getMonthlyPointsHistory(): List<MonthlyPoints> {
        val db = dbHelper.readableDatabase
        val userId = userPrefs.getCurrentUserId()
        if (userId == -1) return emptyList()

        val cursor = db.rawQuery(
            """
            SELECT ${DatabaseHelper.COL_MONTH}, ${DatabaseHelper.COL_YEAR}, 
                   ${DatabaseHelper.COL_POINTS_EARNED}, ${DatabaseHelper.COL_TIER}
            FROM ${DatabaseHelper.TABLE_POINTS_HISTORY}
            WHERE ${DatabaseHelper.COL_USER_ID} = ?
            ORDER BY ${DatabaseHelper.COL_YEAR} DESC, ${DatabaseHelper.COL_MONTH} DESC
            LIMIT 12
            """.trimIndent(),
            arrayOf(userId.toString())
        )

        return cursor.use {
            val history = mutableListOf<MonthlyPoints>()
            while (it.moveToNext()) {
                history.add(
                    MonthlyPoints(
                        year = it.getInt(1),
                        month = it.getInt(0),
                        points = it.getInt(2),
                        tier = it.getString(3)
                    )
                )
            }
            history
        }
    }

    // ==================== HELPER METHODS ====================

    private fun hasLoggedExpenseToday(): Boolean {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(Calendar.getInstance().time)
        val expenses = expenseRepo.getAllExpenses()
        return expenses.any { it.date == today }
    }

    private fun checkNoSpendDay(calendar: Calendar, targetDayOfWeek: Int): Boolean {
        val cal = calendar.clone() as Calendar
        cal.set(Calendar.DAY_OF_WEEK, targetDayOfWeek)
        val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(cal.time)
        val expenses = expenseRepo.getAllExpenses()
        return expenses.none { it.date == dateStr }
    }

    private fun getReceiptCountForMonth(): Int {
        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)
        val startDate = String.format("%04d-%02d-01", currentYear, currentMonth + 1)
        val endDate = String.format("%04d-%02d-31", currentYear, currentMonth + 1)

        val expenses = expenseRepo.getAllExpenses()
        return expenses.count {
            it.date in startDate..endDate && !it.imageUri.isNullOrEmpty()
        }
    }

    private fun sendTierUpgradeNotification(oldTier: String, newTier: String) {
        val perks = tierPerksMap[newTier] ?: return

        val perksList = mutableListOf<String>()
        if (perks.pointMultiplier > 1.0)
            perksList.add("${(perks.pointMultiplier * 100).toInt()}% point boost")
        if (perks.advancedReports)
            perksList.add("Advanced analytics")
        if (perks.customIconPack)
            perksList.add("Custom icons")
        if (perks.exportData)
            perksList.add("Export data to CSV")

        val perksText = if (perksList.isNotEmpty())
            "\n\n✨ New perks: ${perksList.joinToString(", ")}"
        else ""

        val notificationHelper = NotificationHelper(context)
        // This would need to be added to NotificationHelper
        // notificationHelper.sendTierUpgradeNotification(oldTier, newTier, perksText)
    }

    // ==================== ACHIEVEMENT BUILDER ====================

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
        inRangeUnlocked: Boolean,
        quickWinPoints: Int
    ): List<Achievement> {
        val out = mutableListOf<Achievement>()

        val pendingHint = if (!haveEnoughData)
            " — log more activity ($dayOfMonth/$MIN_DAYS_FOR_PROJECTION days)" else ""

        // --- % savings (projection-gated) ---
        listOf(
            Triple("save_10", "Thrifty Spender", 10),
            Triple("save_25", "Smart Saver", 25),
            Triple("save_50", "Super Saver", 50)
        ).forEachIndexed { idx, (id, title, threshold) ->
            val unlocked = haveEnoughData && projectedSavedPct >= threshold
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

        // --- Under Spending Cap ---
        if (maxGoal != null && maxGoal > 0) {
            val basis = if (haveEnoughData) projectedSpend else 0.0
            val progress = if (basis <= 0) 1.0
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

        // --- Sweet Spot ---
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

        // --- Quick Wins ---
        if (quickWinPoints >= POINTS_EARLY_BIRD) {
            out += Achievement(
                id = "early_bird",
                title = "Early Bird",
                description = "Logged your first expense of the day",
                icon = "🌅",
                points = POINTS_EARLY_BIRD,
                unlocked = true,
                progress = 1.0f,
                dateUnlocked = currentDate()
            )
        }

        if (quickWinPoints >= POINTS_WEEKEND_WARRIOR) {
            out += Achievement(
                id = "weekend_warrior",
                title = "Weekend Warrior",
                description = "No spending on both Saturday and Sunday",
                icon = "⚔️",
                points = POINTS_WEEKEND_WARRIOR,
                unlocked = true,
                progress = 1.0f,
                dateUnlocked = currentDate()
            )
        }

        if (quickWinPoints >= POINTS_RECEIPT_MASTER) {
            out += Achievement(
                id = "receipt_master",
                title = "Receipt Master",
                description = "Uploaded 5+ receipts this month",
                icon = "📸",
                points = POINTS_RECEIPT_MASTER,
                unlocked = true,
                progress = 1.0f,
                dateUnlocked = currentDate()
            )
        }

        // --- Tutorial goal acknowledgment ---
        out += Achievement(
            id = "goal_setter",
            title = when (financialGoal) {
                UserPreferencesManager.GOAL_REACH_GOAL -> "Goal Crusher"
                UserPreferencesManager.GOAL_HOUSEHOLD -> "Family CFO"
                UserPreferencesManager.GOAL_SAVE_MONEY -> "Savings Champion"
                UserPreferencesManager.GOAL_TRACK_SPENDING -> "Expense Tracker Pro"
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