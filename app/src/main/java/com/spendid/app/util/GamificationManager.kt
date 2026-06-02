package com.spendid.app.util

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.ExpenseRepository
import com.spendid.app.data.sync.FirebaseSyncManager
import java.util.Calendar
import java.util.UUID

class GamificationManager(private val context: Context) {

    private val dbHelper    = DatabaseHelper.getInstance(context)
    private val budgetRepo  = BudgetRepository(dbHelper, context)
    private val expenseRepo = ExpenseRepository(dbHelper, context)
    private val userPrefs   = UserPreferencesManager(context)
    private val sync        = FirebaseSyncManager(context)

    companion object {
        const val MIN_DAYS_FOR_PROJECTION = 7

        const val POINTS_SAVING_10_PERCENT = 100
        const val POINTS_SAVING_25_PERCENT = 250
        const val POINTS_SAVING_50_PERCENT = 500

        const val POINTS_UNDER_BUDGET_DAILY  = 10
        const val POINTS_STREAK_7_DAYS       = 150
        const val POINTS_STREAK_30_DAYS      = 1000

        const val POINTS_UNDER_SPENDING_CAP  = 400
        const val POINTS_IN_SPENDING_RANGE   = 250

        const val POINTS_TUTORIAL_GOAL_PICKED = 50

        const val POINTS_REDUCE_SPENDING_20  = 300
        const val POINTS_REDUCE_SPENDING_50  = 750

        const val POINTS_EARLY_BIRD       = 5
        const val POINTS_WEEKEND_WARRIOR  = 25
        const val POINTS_RECEIPT_MASTER   = 15
        const val POINTS_NO_SPEND_DAY     = 10
        const val POINTS_WEEKLY_REVIEW    = 20

        const val TIER_BRONZE_THRESHOLD   = 500
        const val TIER_SILVER_THRESHOLD   = 1500
        const val TIER_GOLD_THRESHOLD     = 5000
        const val TIER_PLATINUM_THRESHOLD = 10000
        const val TIER_DIAMOND_THRESHOLD  = 25000
        const val TIER_MASTER_THRESHOLD   = 50000
        const val TIER_LEGEND_THRESHOLD   = 100000

        const val TIER_BEGINNER  = "Beginner Saver"
        const val TIER_BRONZE    = "Bronze Saver"
        const val TIER_SILVER    = "Silver Saver"
        const val TIER_GOLD      = "Gold Saver"
        const val TIER_PLATINUM  = "Platinum Saver"
        const val TIER_DIAMOND   = "Diamond Saver"
        const val TIER_MASTER    = "Master Saver"
        const val TIER_LEGEND    = "Legend Saver"
    }

    // Synchronization lock to prevent race conditions
    private val pointsLock = Any()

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
        TIER_BEGINNER to TierPerks(1.0, false, false, false, "beginner", 1, "#9E9E9E"),
        TIER_BRONZE   to TierPerks(1.0, false, false, false, "bronze",   1, "#CD7F32"),
        TIER_SILVER   to TierPerks(1.1, false, false, false, "silver",   2, "#C0C0C0"),
        TIER_GOLD     to TierPerks(1.2, true,  false, false, "gold",     3, "#FFD700"),
        TIER_PLATINUM to TierPerks(1.3, true,  true,  false, "platinum", 4, "#E5E4E2"),
        TIER_DIAMOND  to TierPerks(1.5, true,  true,  true,  "diamond",  5, "#B9F2FF"),
        TIER_MASTER   to TierPerks(2.0, true,  true,  true,  "master",   5, "#FF6B6B"),
        TIER_LEGEND   to TierPerks(2.5, true,  true,  true,  "legend",   5, "#FFD700")
    )

    fun calculatePoints(): PointsBreakdown {
        var savingsPoints          = 0
        var streakPoints           = 0
        var spendingReductionPoints = 0
        var goalPoints             = 0
        var quickWinPoints         = 0

        val calendar     = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear  = calendar.get(Calendar.YEAR)
        val dayOfMonth   = calendar.get(Calendar.DAY_OF_MONTH)
        val daysInMonth  = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val haveEnoughData = dayOfMonth >= MIN_DAYS_FOR_PROJECTION

        val budget        = budgetRepo.getBudget(currentMonth, currentYear)
        val totalExpenses = expenseRepo.getTotalExpensesForMonth(currentMonth, currentYear)
        val financialGoal = userPrefs.getFinancialGoal()

        goalPoints = when (financialGoal) {
            UserPreferencesManager.GOAL_REACH_GOAL,
            UserPreferencesManager.GOAL_HOUSEHOLD,
            UserPreferencesManager.GOAL_SAVE_MONEY,
            UserPreferencesManager.GOAL_TRACK_SPENDING -> POINTS_TUTORIAL_GOAL_PICKED
            else -> 0
        }

        quickWinPoints += calculateEarlyBirdPoints()
        quickWinPoints += calculateWeekendWarriorPoints(calendar)
        quickWinPoints += calculateReceiptMasterPoints()
        quickWinPoints += calculateNoSpendDayPoints()
        quickWinPoints += calculateWeeklyReviewPoints()

        val projectionFactor = if (dayOfMonth > 0) daysInMonth.toDouble() / dayOfMonth.toDouble() else 1.0
        val projectedSpend   = totalExpenses * projectionFactor

        var currentSavedPct  = 0.0
        var projectedSavedPct = 0.0
        var daysUnderBudget  = 0
        var underCapUnlocked = false
        var inRangeUnlocked  = false

        if (budget != null && budget.amount > 0) {
            currentSavedPct   = (100 - (totalExpenses / budget.amount) * 100).coerceAtLeast(0.0)
            projectedSavedPct = (100 - (projectedSpend / budget.amount) * 100).coerceAtLeast(0.0)

            if (haveEnoughData) {
                savingsPoints = when {
                    projectedSavedPct >= 50 -> POINTS_SAVING_50_PERCENT
                    projectedSavedPct >= 25 -> POINTS_SAVING_25_PERCENT
                    projectedSavedPct >= 10 -> POINTS_SAVING_10_PERCENT
                    else -> 0
                }
            }

            val previousMonth    = if (currentMonth == 0) 11 else currentMonth - 1
            val previousYear     = if (currentMonth == 0) currentYear - 1 else currentYear
            val previousExpenses = expenseRepo.getTotalExpensesForMonth(previousMonth, previousYear)
            if (previousExpenses > 0) {
                val reductionPercent = ((previousExpenses - totalExpenses) / previousExpenses) * 100
                spendingReductionPoints = when {
                    reductionPercent >= 50 -> POINTS_REDUCE_SPENDING_50
                    reductionPercent >= 20 -> POINTS_REDUCE_SPENDING_20
                    else -> 0
                }
            }

            daysUnderBudget = expenseRepo.getDaysUnderBudget()
            streakPoints    = daysUnderBudget * POINTS_UNDER_BUDGET_DAILY
            if (daysUnderBudget >= 30) streakPoints += POINTS_STREAK_30_DAYS
            else if (daysUnderBudget >= 7) streakPoints += POINTS_STREAK_7_DAYS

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

        val currentMonthPointsRaw = savingsPoints + streakPoints + goalPoints +
                spendingReductionPoints + quickWinPoints

        val lifetimePoints = getLifetimePoints()
        val previousTier   = calculateTier(lifetimePoints)
        val currentTier    = calculateTier(lifetimePoints + currentMonthPointsRaw)
        val multiplier     = tierPerksMap[currentTier]?.pointMultiplier ?: 1.0
        val multipliedMonthPoints = (currentMonthPointsRaw * multiplier).toInt()
        val totalPoints    = lifetimePoints + multipliedMonthPoints

        // Thread-safe points saving with duplicate prevention
        synchronized(pointsLock) {
            if (!isPointsSavedForCurrentMonth()) {
                saveMonthlyPoints(multipliedMonthPoints, currentTier, generateAchievementId())
                if (previousTier != currentTier) {
                    sendTierUpgradeNotification(previousTier, currentTier)
                }
            }
        }

        val tierProgress = calculateTierProgress(totalPoints, currentTier)

        val achievements = buildAchievements(
            haveEnoughData      = haveEnoughData,
            dayOfMonth          = dayOfMonth,
            currentSavedPct     = currentSavedPct,
            projectedSavedPct   = projectedSavedPct,
            projectedSpend      = projectedSpend,
            daysUnderBudget     = daysUnderBudget,
            reductionPoints     = spendingReductionPoints,
            tutorialGoalPoints  = goalPoints,
            financialGoal       = financialGoal,
            minGoal             = budget?.minGoal,
            maxGoal             = budget?.maxGoal,
            underCapUnlocked    = underCapUnlocked,
            inRangeUnlocked     = inRangeUnlocked,
            quickWinPoints      = quickWinPoints
        )

        return PointsBreakdown(
            totalPoints             = totalPoints,
            lifetimePoints          = lifetimePoints,
            currentMonthPoints      = multipliedMonthPoints,
            savingsPoints           = savingsPoints,
            streakPoints            = streakPoints,
            goalPoints              = goalPoints,
            spendingReductionPoints = spendingReductionPoints,
            quickWinPoints          = quickWinPoints,
            tier                    = currentTier,
            tierPerks               = tierPerksMap[currentTier]!!,
            tierProgress            = tierProgress,
            achievements            = achievements,
            monthlyPointsHistory    = getMonthlyPointsHistory()
        )
    }

    // Generate unique ID for each achievement to prevent duplicate saving
    private fun generateAchievementId(): String {
        return "${System.currentTimeMillis()}_${UUID.randomUUID()}"
    }

    // ==================== QUICK WIN CALCULATIONS ====================

    private fun calculateEarlyBirdPoints(): Int {
        val lastExpenseDate = userPrefs.getLastExpenseDate()
        val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        return if (lastExpenseDate != today && hasLoggedExpenseToday()) {
            userPrefs.setLastExpenseDate(today)
            POINTS_EARLY_BIRD
        } else 0
    }

    private fun calculateWeekendWarriorPoints(calendar: Calendar): Int {
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        if (!isWeekend) return 0
        val saturdayNoSpend = checkNoSpendDay(calendar, Calendar.SATURDAY)
        val sundayNoSpend   = checkNoSpendDay(calendar, Calendar.SUNDAY)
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
            return if (noSpendCount <= 3) POINTS_NO_SPEND_DAY else 0
        }
        return 0
    }

    private fun calculateWeeklyReviewPoints(): Int {
        val lastReviewDate = userPrefs.getLastWeeklyReviewDate()
        val calendar       = Calendar.getInstance()
        val currentWeek    = calendar.get(Calendar.WEEK_OF_YEAR)
        return if (lastReviewDate != currentWeek &&
            calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
        ) {
            userPrefs.setLastWeeklyReviewDate(currentWeek)
            POINTS_WEEKLY_REVIEW
        } else 0
    }

    // ==================== TIER CALCULATIONS ====================

    private fun calculateTier(totalPoints: Int): String = when {
        totalPoints >= TIER_LEGEND_THRESHOLD   -> TIER_LEGEND
        totalPoints >= TIER_MASTER_THRESHOLD   -> TIER_MASTER
        totalPoints >= TIER_DIAMOND_THRESHOLD  -> TIER_DIAMOND
        totalPoints >= TIER_PLATINUM_THRESHOLD -> TIER_PLATINUM
        totalPoints >= TIER_GOLD_THRESHOLD     -> TIER_GOLD
        totalPoints >= TIER_SILVER_THRESHOLD   -> TIER_SILVER
        totalPoints >= TIER_BRONZE_THRESHOLD   -> TIER_BRONZE
        else                                   -> TIER_BEGINNER
    }

    private fun calculateTierProgress(totalPoints: Int, currentTier: String): TierProgress {
        val thresholds = listOf(
            TIER_BRONZE   to TIER_BRONZE_THRESHOLD,
            TIER_SILVER   to TIER_SILVER_THRESHOLD,
            TIER_GOLD     to TIER_GOLD_THRESHOLD,
            TIER_PLATINUM to TIER_PLATINUM_THRESHOLD,
            TIER_DIAMOND  to TIER_DIAMOND_THRESHOLD,
            TIER_MASTER   to TIER_MASTER_THRESHOLD,
            TIER_LEGEND   to TIER_LEGEND_THRESHOLD
        )

        val currentIndex = thresholds.indexOfFirst { it.first == currentTier }

        if (currentIndex == -1) {
            val nextTier = thresholds.firstOrNull()
            return if (nextTier != null) {
                TierProgress(
                    currentTier          = TIER_BEGINNER,
                    nextTier             = nextTier.first,
                    pointsToNextTier     = nextTier.second - totalPoints,
                    pointsInCurrentTier  = totalPoints,
                    progressPercent      = ((totalPoints.toFloat() / nextTier.second) * 100)
                        .toInt().coerceIn(0, 100),
                    nextTierPerks        = tierPerksMap[nextTier.first]
                )
            } else {
                TierProgress(TIER_BEGINNER, null, 0, totalPoints, 100, null)
            }
        }

        val nextTier = thresholds.getOrNull(currentIndex + 1)
            ?: return TierProgress(
                currentTier         = currentTier,
                nextTier            = null,
                pointsToNextTier    = 0,
                pointsInCurrentTier = totalPoints - thresholds[currentIndex].second,
                progressPercent     = 100,
                nextTierPerks       = null
            )

        val currentThreshold    = thresholds[currentIndex].second
        val nextThreshold       = nextTier.second
        val pointsInCurrentTier = totalPoints - currentThreshold
        val pointsNeeded        = nextThreshold - currentThreshold

        // FIXED: Division by zero protection
        val progressPercent = if (pointsNeeded > 0) {
            ((pointsInCurrentTier.toFloat() / pointsNeeded) * 100)
                .toInt().coerceIn(0, 100)
        } else {
            100
        }

        return TierProgress(
            currentTier         = currentTier,
            nextTier            = nextTier.first,
            pointsToNextTier    = pointsNeeded - pointsInCurrentTier,
            pointsInCurrentTier = pointsInCurrentTier,
            progressPercent     = progressPercent,
            nextTierPerks       = tierPerksMap[nextTier.first]
        )
    }

    // ==================== DATABASE OPERATIONS ====================

    private fun getLifetimePoints(): Int {
        val db     = dbHelper.readableDatabase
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
        return cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    /**
     * Saves this month's points to SQLite with duplicate prevention.
     * Uses INSERT OR IGNORE to prevent race conditions.
     */
    private fun saveMonthlyPoints(points: Int, tier: String, achievementId: String) {
        val db     = dbHelper.writableDatabase
        val userId = userPrefs.getCurrentUserId()
        if (userId == -1) return

        val calendar = Calendar.getInstance()
        val month    = calendar.get(Calendar.MONTH)
        val year     = calendar.get(Calendar.YEAR)

        val contentValues = ContentValues().apply {
            put(DatabaseHelper.COL_USER_ID,      userId)
            put(DatabaseHelper.COL_POINTS_EARNED, points)
            put(DatabaseHelper.COL_TIER,          tier)
            put(DatabaseHelper.COL_MONTH,         month)
            put(DatabaseHelper.COL_YEAR,          year)
            put(DatabaseHelper.COL_DATE_EARNED,   System.currentTimeMillis())
            put(DatabaseHelper.COL_ACHIEVEMENT_ID, achievementId)
        }

        // Use insertWithOnConflict to prevent duplicates
        val result = db.insertWithOnConflict(
            DatabaseHelper.TABLE_POINTS_HISTORY,
            null,
            contentValues,
            SQLiteDatabase.CONFLICT_IGNORE
        )

        // Only push to Firebase if this was a new record (not a duplicate)
        if (result != -1L) {
            sync.pushPointsHistory(month, year, points, tier)
        }
    }

    private fun isPointsSavedForCurrentMonth(): Boolean {
        val db     = dbHelper.readableDatabase
        val userId = userPrefs.getCurrentUserId()
        if (userId == -1) return false

        val calendar     = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear  = calendar.get(Calendar.YEAR)

        val cursor = db.rawQuery(
            """
            SELECT COUNT(*) FROM ${DatabaseHelper.TABLE_POINTS_HISTORY}
            WHERE ${DatabaseHelper.COL_USER_ID} = ?
            AND ${DatabaseHelper.COL_MONTH} = ?
            AND ${DatabaseHelper.COL_YEAR} = ?
            """.trimIndent(),
            arrayOf(userId.toString(), currentMonth.toString(), currentYear.toString())
        )
        return cursor.use { if (it.moveToFirst()) it.getInt(0) > 0 else false }
    }

    private fun getMonthlyPointsHistory(): List<MonthlyPoints> {
        val db     = dbHelper.readableDatabase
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
                        year   = it.getInt(1),
                        month  = it.getInt(0),
                        points = it.getInt(2),
                        tier   = it.getString(3)
                    )
                )
            }
            history
        }
    }

    // ==================== HELPER METHODS ====================

    private fun hasLoggedExpenseToday(): Boolean {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(Calendar.getInstance().time)
        return expenseRepo.getAllExpenses().any { it.date == today }
    }

    private fun checkNoSpendDay(calendar: Calendar, targetDayOfWeek: Int): Boolean {
        val cal = calendar.clone() as Calendar
        cal.set(Calendar.DAY_OF_WEEK, targetDayOfWeek)
        val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(cal.time)
        return expenseRepo.getAllExpenses().none { it.date == dateStr }
    }

    private fun getReceiptCountForMonth(): Int {
        val calendar     = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear  = calendar.get(Calendar.YEAR)
        val startDate    = String.format("%04d-%02d-01", currentYear, currentMonth + 1)
        val endDate      = String.format("%04d-%02d-31", currentYear, currentMonth + 1)
        return expenseRepo.getAllExpenses().count {
            it.date in startDate..endDate && !it.imageUri.isNullOrEmpty()
        }
    }

    private fun sendTierUpgradeNotification(oldTier: String, newTier: String) {
        val perks = tierPerksMap[newTier] ?: return
        val perksList = mutableListOf<String>()
        if (perks.pointMultiplier > 1.0)
            perksList.add("${(perks.pointMultiplier * 100).toInt()}% point boost")
        if (perks.advancedReports) perksList.add("Advanced analytics")
        if (perks.customIconPack)  perksList.add("Custom icons")
        if (perks.exportData)      perksList.add("Export data to CSV")
        // NotificationHelper.sendTierUpgradeNotification() can be wired up here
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
        val out         = mutableListOf<Achievement>()
        val pendingHint = if (!haveEnoughData)
            " — log more activity ($dayOfMonth/$MIN_DAYS_FOR_PROJECTION days)" else ""

        listOf(
            Triple("save_10", "Thrifty Spender", 10),
            Triple("save_25", "Smart Saver",     25),
            Triple("save_50", "Super Saver",     50)
        ).forEachIndexed { idx, (id, title, threshold) ->
            val unlocked = haveEnoughData && projectedSavedPct >= threshold
            val basePct  = if (haveEnoughData) projectedSavedPct else currentSavedPct
            val progress = (basePct / threshold).coerceIn(0.0, 1.0).toFloat()
            val points   = when (idx) {
                0    -> POINTS_SAVING_10_PERCENT
                1    -> POINTS_SAVING_25_PERCENT
                else -> POINTS_SAVING_50_PERCENT
            }
            val icon = when (idx) { 0 -> "💰"; 1 -> "💎"; else -> "👑" }
            out += Achievement(id, title,
                "End the month with $threshold% of your budget unspent$pendingHint",
                icon, points, unlocked, progress,
                if (unlocked) currentDate() else null)
        }

        out += Achievement("streak_7", "Week Warrior",
            "Stay under your daily budget on 7 days this month",
            "🔥", POINTS_STREAK_7_DAYS, daysUnderBudget >= 7,
            (daysUnderBudget / 7.0).coerceIn(0.0, 1.0).toFloat(),
            if (daysUnderBudget >= 7) currentDate() else null)

        out += Achievement("streak_30", "Monthly Master",
            "Stay under your daily budget on 30 days this month",
            "🌟", POINTS_STREAK_30_DAYS, daysUnderBudget >= 30,
            (daysUnderBudget / 30.0).coerceIn(0.0, 1.0).toFloat(),
            if (daysUnderBudget >= 30) currentDate() else null)

        val reductionProgress = when {
            reductionPoints >= POINTS_REDUCE_SPENDING_50 -> 1.0f
            reductionPoints >= POINTS_REDUCE_SPENDING_20 -> 0.5f
            else -> 0.0f
        }
        out += Achievement("reduce_spending", "Budget Optimizer",
            "Reduce monthly spending by 20% vs last month",
            "📉", POINTS_REDUCE_SPENDING_20,
            reductionPoints >= POINTS_REDUCE_SPENDING_20, reductionProgress,
            if (reductionPoints >= POINTS_REDUCE_SPENDING_20) currentDate() else null)

        if (maxGoal != null && maxGoal > 0) {
            val basis    = if (haveEnoughData) projectedSpend else 0.0
            val progress = if (basis <= 0) 1.0
            else (1.0 - (basis / maxGoal)).coerceIn(0.0, 1.0)
            out += Achievement("under_spending_cap", "Under Spending Cap",
                "Project end-of-month spending under R${"%.0f".format(maxGoal)}$pendingHint",
                "🛡️", POINTS_UNDER_SPENDING_CAP, underCapUnlocked, progress.toFloat(),
                if (underCapUnlocked) currentDate() else null)
        }

        if (minGoal != null && minGoal > 0 && maxGoal != null && maxGoal > 0 && minGoal < maxGoal) {
            val basis    = if (haveEnoughData) projectedSpend else 0.0
            val progress = when {
                basis in minGoal..maxGoal             -> 1.0
                basis < minGoal && minGoal > 0        -> (basis / minGoal).coerceIn(0.0, 1.0)
                basis > maxGoal && basis > 0          -> (maxGoal / basis).coerceIn(0.0, 1.0)
                else                                  -> 0.0
            }
            out += Achievement("in_spending_range", "Spending Sweet Spot",
                "Project end-of-month spending between R${"%.0f".format(minGoal)} " +
                        "and R${"%.0f".format(maxGoal)}$pendingHint",
                "🎯", POINTS_IN_SPENDING_RANGE, inRangeUnlocked, progress.toFloat(),
                if (inRangeUnlocked) currentDate() else null)
        }

        if (quickWinPoints >= POINTS_EARLY_BIRD) {
            out += Achievement("early_bird", "Early Bird",
                "Logged your first expense of the day",
                "🌅", POINTS_EARLY_BIRD, true, 1.0f, currentDate())
        }
        if (quickWinPoints >= POINTS_WEEKEND_WARRIOR) {
            out += Achievement("weekend_warrior", "Weekend Warrior",
                "No spending on both Saturday and Sunday",
                "⚔️", POINTS_WEEKEND_WARRIOR, true, 1.0f, currentDate())
        }
        if (quickWinPoints >= POINTS_RECEIPT_MASTER) {
            out += Achievement("receipt_master", "Receipt Master",
                "Uploaded 5+ receipts this month",
                "📸", POINTS_RECEIPT_MASTER, true, 1.0f, currentDate())
        }

        out += Achievement(
            id          = "goal_setter",
            title       = when (financialGoal) {
                UserPreferencesManager.GOAL_REACH_GOAL    -> "Goal Crusher"
                UserPreferencesManager.GOAL_HOUSEHOLD     -> "Family CFO"
                UserPreferencesManager.GOAL_SAVE_MONEY    -> "Savings Champion"
                UserPreferencesManager.GOAL_TRACK_SPENDING -> "Expense Tracker Pro"
                else                                       -> "Goal Setter"
            },
            description  = "You picked: $financialGoal",
            icon         = "📌",
            points       = POINTS_TUTORIAL_GOAL_PICKED,
            unlocked     = tutorialGoalPoints >= POINTS_TUTORIAL_GOAL_PICKED,
            progress     = if (tutorialGoalPoints >= POINTS_TUTORIAL_GOAL_PICKED) 1.0f else 0.0f,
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