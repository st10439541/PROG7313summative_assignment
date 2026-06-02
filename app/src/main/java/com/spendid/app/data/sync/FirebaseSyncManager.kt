package com.spendid.app.data.sync

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Budget
import com.spendid.app.data.model.Category
import com.spendid.app.data.model.Expense
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.CategoryRepository
import com.spendid.app.data.repository.ExpenseRepository

/**
 * FirebaseSyncManager — bridges SQLite (source of truth) and Firebase Realtime Database.
 *
 * Rules:
 * - All reads come from SQLite — never from Firebase directly.
 * - All writes go to SQLite first, then push to Firebase.
 * - On login, pull from Firebase into SQLite to restore data on new devices.
 * - Every push is fire-and-forget — failures are logged but never block the UI.
 * - Firebase offline persistence (setPersistenceEnabled) handles queuing
 * writes made while offline; no extra logic needed here.
 *
 * RTDB path layout (matches confirmed export):
 * users/{uid}/profile/
 * users/{uid}/expenses/{expenseId}/
 * users/{uid}/budgets/{month}_{year}/
 * users/{uid}/categories/{categoryId}/
 * users/{uid}/points_history/{month}_{year}/
 */
class FirebaseSyncManager(private val context: Context) {

    companion object {
        private const val TAG = "FirebaseSync"

        // Top-level node names — must match RTDB exactly
        private const val NODE_USERS          = "users"
        private const val NODE_PROFILE        = "profile"
        private const val NODE_EXPENSES       = "expenses"
        private const val NODE_BUDGETS        = "budgets"
        private const val NODE_CATEGORIES     = "categories"
        private const val NODE_POINTS_HISTORY = "points_history"
    }

    private val auth    = FirebaseAuth.getInstance()
    private val databaseUrl = "https://spendid-48319-default-rtdb.europe-west1.firebasedatabase.app"
    private val rtdb    = FirebaseDatabase.getInstance(databaseUrl).reference

    private val dbHelper      = DatabaseHelper.getInstance(context)
    private val expenseRepo   = ExpenseRepository(dbHelper, context)
    private val budgetRepo    = BudgetRepository(dbHelper, context)
    private val categoryRepo  = CategoryRepository(dbHelper, context)

    /** Null if no user is signed into Firebase — all push/pull methods guard against this. */
    private val uid get() = auth.currentUser?.uid

    /** Shorthand: users/{uid} */
    private val userRef get() = uid?.let { rtdb.child(NODE_USERS).child(it) }

    // =========================================================
    // PUSH — SQLite → Firebase
    // =========================================================

    /**
     * Push a single expense.
     * Call immediately after a successful insertExpense() in ExpenseRepository.
     *
     * Path: users/{uid}/expenses/{expense.id}
     */
    fun pushExpense(expense: Expense) {
        val ref = userRef?.child(NODE_EXPENSES)?.child(expense.id.toString()) ?: return
        val data = mapOf(
            "id"          to expense.id,
            "amount"      to expense.amount,
            "description" to expense.description,
            "categoryId"  to expense.categoryId,
            "date"        to expense.date,
            "time"        to expense.time,
            "imageUri"    to (expense.imageUri ?: "")
        )
        ref.setValue(data)
            .addOnSuccessListener { Log.d(TAG, "pushExpense OK: ${expense.id}") }
            .addOnFailureListener { Log.e(TAG, "pushExpense FAIL: ${it.message}") }
    }

    /**
     * Remove an expense node from Firebase.
     * Call immediately after a successful deleteExpense() in ExpenseRepository.
     *
     * Path: users/{uid}/expenses/{expenseId}
     */
    fun deleteExpense(expenseId: Int) {
        userRef?.child(NODE_EXPENSES)?.child(expenseId.toString())?.removeValue()
            ?.addOnSuccessListener { Log.d(TAG, "deleteExpense OK: $expenseId") }
            ?.addOnFailureListener { Log.e(TAG, "deleteExpense FAIL: ${it.message}") }
    }

    /**
     * Push a budget entry.
     * Call immediately after a successful saveBudget() in BudgetRepository.
     *
     * Path: users/{uid}/budgets/{month}_{year}
     * Key format matches confirmed export: "5_2025"
     */
    fun pushBudget(budget: Budget) {
        val key = "${budget.month}_${budget.year}"
        val ref = userRef?.child(NODE_BUDGETS)?.child(key) ?: return
        val data = mapOf(
            "amount"  to budget.amount,
            "month"   to budget.month,
            "year"    to budget.year,
            "minGoal" to (budget.minGoal ?: 0.0),
            "maxGoal" to (budget.maxGoal ?: 0.0)
        )
        ref.setValue(data)
            .addOnSuccessListener { Log.d(TAG, "pushBudget OK: $key") }
            .addOnFailureListener { Log.e(TAG, "pushBudget FAIL: ${it.message}") }
    }

    /**
     * Push a user-created category.
     * Call immediately after a successful insertCategory() in CategoryRepository.
     *
     * Path: users/{uid}/categories/{categoryId}
     */
    fun pushCategory(category: Category) {
        val ref = userRef?.child(NODE_CATEGORIES)?.child(category.categoryId.toString()) ?: return
        val data = mapOf(
            "categoryId" to category.categoryId,
            "name"       to category.name,
            "icon"       to category.icon
        )
        ref.setValue(data)
            .addOnSuccessListener { Log.d(TAG, "pushCategory OK: ${category.name}") }
            .addOnFailureListener { Log.e(TAG, "pushCategory FAIL: ${it.message}") }
    }

    /**
     * Push (or update) the user profile fields.
     * Call after tutorial completion, profile edits, or settings changes.
     *
     * Uses updateChildren() so only the supplied fields are written —
     * other fields already in Firebase are not overwritten.
     *
     * Path: users/{uid}/profile
     */
    fun pushUserProfile(
        displayName: String,
        financialGoal: String,
        spendingHabit: String,
        budgetAlerts: Boolean,
        dailyReminder: Boolean,
        badgeNotifications: Boolean,
        tutorialCompleted: Boolean,
        username: String = ""
    ) {
        val ref = userRef?.child(NODE_PROFILE) ?: return
        val data = mutableMapOf<String, Any>(
            "displayName"        to displayName,
            "financialGoal"      to financialGoal,
            "spendingHabit"      to spendingHabit,
            "budgetAlerts"       to budgetAlerts,
            "dailyReminder"      to dailyReminder,
            "badgeNotifications" to badgeNotifications,
            "tutorialCompleted"  to tutorialCompleted
        )
        // Only include username if provided — avoids overwriting with empty string
        if (username.isNotEmpty()) data["username"] = username

        ref.updateChildren(data)
            .addOnSuccessListener { Log.d(TAG, "pushUserProfile OK") }
            .addOnFailureListener { Log.e(TAG, "pushUserProfile FAIL: ${it.message}") }
    }

    /**
     * Push gamification points for a given month.
     * Call from GamificationManager.saveMonthlyPoints().
     *
     * Path: users/{uid}/points_history/{month}_{year}/{pushId}
     * Key format: "5_2025" — records stack safely via push internal keys.
     */
    fun pushPointsHistory(month: Int, year: Int, points: Int, tier: String) {
        val key = "${month}_${year}"

        // FIX INTEGRATED: Appended .push() here to create unique random subkeys
        // This stops newer point transactions from completely wiping out older ones!
        val ref = userRef?.child(NODE_POINTS_HISTORY)?.child(key)?.push() ?: return

        val data = mapOf(
            "points"     to points,
            "tier"       to tier,
            "month"      to month,
            "year"       to year,
            "dateEarned" to System.currentTimeMillis()
        )
        ref.setValue(data)
            .addOnSuccessListener { Log.d(TAG, "pushPointsHistory OK: Appended to node $key") }
            .addOnFailureListener { Log.e(TAG, "pushPointsHistory FAIL: ${it.message}") }
    }

    // =========================================================
    // PULL — Firebase → SQLite  (called once on login)
    // =========================================================

    /**
     * Downloads all data for the current user from Firebase and merges
     * it into SQLite. Existing SQLite records are never overwritten —
     * only missing records are inserted (safe to call multiple times).
     *
     * Pulls: expenses, budgets, categories (profile is read from SQLite via UserRepository).
     * onComplete fires when all three pulls have finished (or failed gracefully).
     */
    fun pullAllOnLogin(onComplete: () -> Unit) {
        val uid = uid ?: run {
            Log.w(TAG, "pullAllOnLogin: no Firebase user — skipping")
            onComplete()
            return
        }

        val base = rtdb.child(NODE_USERS).child(uid)

        // Simple counter: onComplete fires when all 3 sections are done
        var completedSections = 0
        val totalSections = 3

        fun sectionDone(name: String) {
            completedSections++
            Log.d(TAG, "pull section done: $name ($completedSections/$totalSections)")
            if (completedSections >= totalSections) onComplete()
        }

        // ── Expenses ──────────────────────────────────────────
        base.child(NODE_EXPENSES)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    // Build a set of IDs already in SQLite for fast lookup
                    val existingIds = expenseRepo.getAllExpenses().map { it.id }.toSet()

                    snapshot.children.forEach { child ->
                        runCatching {
                            val id = (child.child("id")
                                .getValue(Long::class.java) ?: return@forEach).toInt()

                            // Skip if SQLite already has this record
                            if (id in existingIds) return@forEach

                            val amount      = child.child("amount")
                                .getValue(Double::class.java) ?: 0.0
                            val description = child.child("description")
                                .getValue(String::class.java) ?: ""
                            val categoryId  = (child.child("categoryId")
                                .getValue(Long::class.java) ?: 1L).toInt()
                            val date        = child.child("date")
                                .getValue(String::class.java) ?: ""
                            val time        = child.child("time")
                                .getValue(String::class.java) ?: ""
                            val imageUri    = child.child("imageUri")
                                .getValue(String::class.java)?.ifEmpty { null }

                            expenseRepo.insertExpense(
                                amount, description, categoryId, date, time, imageUri
                            )
                        }.onFailure {
                            Log.e(TAG, "Error parsing expense: ${it.message}")
                        }
                    }
                    sectionDone(NODE_EXPENSES)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e(TAG, "Pull expenses cancelled: ${error.message}")
                    sectionDone(NODE_EXPENSES) // always advance counter
                }
            })

        // ── Budgets ───────────────────────────────────────────
        base.child(NODE_BUDGETS)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    snapshot.children.forEach { child ->
                        runCatching {
                            val amount  = child.child("amount")
                                .getValue(Double::class.java) ?: return@forEach
                            val month   = (child.child("month")
                                .getValue(Long::class.java) ?: return@forEach).toInt()
                            val year    = (child.child("year")
                                .getValue(Long::class.java) ?: return@forEach).toInt()
                            val minGoal = child.child("minGoal")
                                .getValue(Double::class.java)?.takeIf { it > 0 }
                            val maxGoal = child.child("maxGoal")
                                .getValue(Double::class.java)?.takeIf { it > 0 }

                            // saveBudget upserts — safe to call even if record exists
                            budgetRepo.saveBudget(amount, month, year, minGoal, maxGoal)
                        }.onFailure {
                            Log.e(TAG, "Error parsing budget: ${it.message}")
                        }
                    }
                    sectionDone(NODE_BUDGETS)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e(TAG, "Pull budgets cancelled: ${error.message}")
                    sectionDone(NODE_BUDGETS)
                }
            })

        // ── Categories ────────────────────────────────────────
        base.child(NODE_CATEGORIES)
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    snapshot.children.forEach { child ->
                        runCatching {
                            val name = child.child("name")
                                .getValue(String::class.java) ?: return@forEach
                            val icon = child.child("icon")
                                .getValue(String::class.java) ?: "📦"

                            // insertCategory returns -1 for duplicates — safe to call always
                            categoryRepo.insertCategory(name, icon)
                        }.onFailure {
                            Log.e(TAG, "Error parsing category: ${it.message}")
                        }
                    }
                    sectionDone(NODE_CATEGORIES)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e(TAG, "Pull categories cancelled: ${error.message}")
                    sectionDone(NODE_CATEGORIES)
                }
            })
    }
}