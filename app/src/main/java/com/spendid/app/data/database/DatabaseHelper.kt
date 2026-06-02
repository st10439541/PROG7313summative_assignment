package com.spendid.app.data.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

class DatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {

        const val DATABASE_NAME = "spendid.db"
        const val DATABASE_VERSION = 11  // BUMPED to trigger migration cleanup

        // ================= USERS =================
        const val TABLE_USERS = "users"
        const val COL_ID = "id"
        const val COL_USERNAME = "username"
        const val COL_PASSWORD_HASH = "passwordHash"
        const val COL_SALT = "salt"
        const val COL_TUTORIAL_COMPLETED = "tutorialCompleted"
        const val COL_DISPLAY_NAME = "displayName"

        // ================= TUTORIAL OPTIONS =================
        const val COL_FINANCIAL_GOAL = "financialGoal"
        const val COL_SPENDING_HABIT = "spendingHabit"
        const val COL_BUDGET_ALERTS = "budgetAlerts"
        const val COL_DAILY_REMINDER = "dailyReminder"
        const val COL_BADGE_NOTIFICATIONS = "badgeNotifications"
        const val COL_DARK_MODE = "darkMode"

        // ================= EXPENSES =================
        const val TABLE_EXPENSES = "expenses"
        const val COL_EXPENSE_ID = "id"
        const val COL_AMOUNT = "amount"
        const val COL_DESCRIPTION = "description"
        const val COL_EXPENSE_CATEGORY_ID = "expenseCategoryId"
        const val COL_DATE = "date"
        const val COL_START_TIME = "startTime"
        const val COL_END_TIME = "endTime"
        const val COL_IMAGE_URI = "imageUri"

        // ================= BUDGET =================
        const val TABLE_BUDGET = "budget"
        const val COL_BUDGET_ID = "id"
        const val COL_BUDGET_AMOUNT = "amount"
        const val COL_BUDGET_MONTH = "month"
        const val COL_BUDGET_YEAR = "year"
        const val COL_BUDGET_MIN_GOAL = "min_goal"
        const val COL_BUDGET_MAX_GOAL = "max_goal"

        // ================= CATEGORIES =================
        const val TABLE_CATEGORIES = "categories"
        const val COL_CATEGORY_ID = "categoryId"
        const val COL_CATEGORY_NAME = "name"
        const val COL_CATEGORY_ICON = "icon"

        // ================= POINTS HISTORY =================
        const val TABLE_POINTS_HISTORY = "points_history"
        const val COL_USER_ID = "userId"
        const val COL_POINTS_EARNED = "pointsEarned"
        const val COL_TIER = "tier"
        const val COL_MONTH = "month"
        const val COL_YEAR = "year"
        const val COL_DATE_EARNED = "dateEarned"
        const val COL_ACHIEVEMENT_ID = "achievementId"  // NEW: prevents double-counting

        // ================= SINGLETON =================
        @Volatile
        private var INSTANCE: DatabaseHelper? = null

        fun getInstance(context: Context): DatabaseHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DatabaseHelper(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        // Helper to safely check if a column exists
        fun columnExists(db: SQLiteDatabase, table: String, column: String): Boolean {
            val cursor = db.rawQuery("PRAGMA table_info($table)", null)
            val exists = cursor.use {
                while (it.moveToNext()) {
                    if (it.getString(1) == column) return@use true
                }
                false
            }
            return exists
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly) {
            db.execSQL("PRAGMA foreign_keys=ON;")
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        createAllTables(db)
        seedDefaultData(db)
    }

    private fun createAllTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_USERS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_USERNAME TEXT NOT NULL UNIQUE,
                $COL_PASSWORD_HASH TEXT NOT NULL,
                $COL_SALT TEXT NOT NULL DEFAULT '',
                $COL_DISPLAY_NAME TEXT NOT NULL DEFAULT '',
                $COL_TUTORIAL_COMPLETED INTEGER NOT NULL DEFAULT 0,
                $COL_FINANCIAL_GOAL TEXT DEFAULT '',
                $COL_SPENDING_HABIT TEXT DEFAULT '',
                $COL_BUDGET_ALERTS INTEGER DEFAULT 1,
                $COL_DAILY_REMINDER INTEGER DEFAULT 1,
                $COL_BADGE_NOTIFICATIONS INTEGER DEFAULT 0,
                $COL_DARK_MODE INTEGER DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CATEGORIES (
                $COL_CATEGORY_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CATEGORY_NAME TEXT NOT NULL UNIQUE,
                $COL_CATEGORY_ICON TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_EXPENSES (
                $COL_EXPENSE_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_AMOUNT REAL NOT NULL,
                $COL_DESCRIPTION TEXT NOT NULL,
                $COL_EXPENSE_CATEGORY_ID INTEGER NOT NULL,
                $COL_DATE TEXT NOT NULL,
                $COL_START_TIME TEXT NOT NULL,
                $COL_END_TIME TEXT NOT NULL,
                $COL_IMAGE_URI TEXT,
                FOREIGN KEY ($COL_EXPENSE_CATEGORY_ID)
                REFERENCES $TABLE_CATEGORIES($COL_CATEGORY_ID)
                ON DELETE SET DEFAULT
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_BUDGET (
                $COL_BUDGET_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_BUDGET_AMOUNT REAL NOT NULL,
                $COL_BUDGET_MONTH INTEGER NOT NULL,
                $COL_BUDGET_YEAR INTEGER NOT NULL,
                $COL_BUDGET_MIN_GOAL REAL,
                $COL_BUDGET_MAX_GOAL REAL,
                UNIQUE($COL_BUDGET_MONTH, $COL_BUDGET_YEAR)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_POINTS_HISTORY (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_USER_ID INTEGER NOT NULL,
                $COL_POINTS_EARNED INTEGER NOT NULL,
                $COL_TIER TEXT NOT NULL,
                $COL_MONTH INTEGER NOT NULL,
                $COL_YEAR INTEGER NOT NULL,
                $COL_DATE_EARNED INTEGER NOT NULL,
                $COL_ACHIEVEMENT_ID TEXT,
                UNIQUE($COL_USER_ID, $COL_MONTH, $COL_YEAR, $COL_ACHIEVEMENT_ID)
            )
            """.trimIndent()
        )
    }

    private fun seedDefaultData(db: SQLiteDatabase) {
        val defaultCategories = listOf(
            "Food" to "🍔",
            "Transport" to "🚗",
            "Health" to "💊",
            "Shopping" to "🛒",
            "Entertainment" to "🎬",
            "Other" to "📦"
        )

        for ((name, icon) in defaultCategories) {
            db.execSQL(
                "INSERT INTO $TABLE_CATEGORIES ($COL_CATEGORY_NAME, $COL_CATEGORY_ICON) VALUES ('$name', '$icon')"
            )
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Use transaction for atomic migration
        db.beginTransaction()
        try {
            Log.d("DatabaseHelper", "Upgrading from version $oldVersion to $newVersion")

            // Progressive migrations with defensive checks
            if (oldVersion < 5) {
                upgradeToVersion5(db)
            }
            if (oldVersion < 6) {
                upgradeToVersion6(db)
            }
            if (oldVersion < 7) {
                upgradeToVersion7(db)
            }
            if (oldVersion < 8) {
                upgradeToVersion8(db)
            }
            if (oldVersion < 9) {
                upgradeToVersion9(db)
            }
            if (oldVersion < 10) {
                upgradeToVersion10(db)
            }
            if (oldVersion < 11) {
                upgradeToVersion11(db)
            }

            db.setTransactionSuccessful()
            Log.d("DatabaseHelper", "Migration completed successfully")
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Migration failed!", e)
            throw e  // Re-throw to trigger fallback
        } finally {
            db.endTransaction()
        }
    }

    private fun upgradeToVersion5(db: SQLiteDatabase) {
        try {
            val columnsToAdd = mapOf(
                COL_FINANCIAL_GOAL to "TEXT DEFAULT ''",
                COL_SPENDING_HABIT to "TEXT DEFAULT ''",
                COL_BUDGET_ALERTS to "INTEGER DEFAULT 1",
                COL_DAILY_REMINDER to "INTEGER DEFAULT 1",
                COL_BADGE_NOTIFICATIONS to "INTEGER DEFAULT 0",
                COL_DARK_MODE to "INTEGER DEFAULT 0"
            )
            for ((column, type) in columnsToAdd) {
                if (!columnExists(db, TABLE_USERS, column)) {
                    db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $column $type")
                }
            }
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v5", e)
            throw e
        }
    }

    private fun upgradeToVersion6(db: SQLiteDatabase) {
        try {
            // Check if budget table exists before creating
            val cursor = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='$TABLE_BUDGET'",
                null
            )
            val tableExists = cursor.use { it.moveToFirst() }
            if (!tableExists) {
                db.execSQL(
                    """
                    CREATE TABLE $TABLE_BUDGET (
                        $COL_BUDGET_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        $COL_BUDGET_AMOUNT REAL NOT NULL,
                        $COL_BUDGET_MONTH INTEGER NOT NULL,
                        $COL_BUDGET_YEAR INTEGER NOT NULL,
                        $COL_BUDGET_MIN_GOAL REAL,
                        $COL_BUDGET_MAX_GOAL REAL,
                        UNIQUE($COL_BUDGET_MONTH, $COL_BUDGET_YEAR)
                    )
                    """.trimIndent()
                )
            }
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v6", e)
            throw e
        }
    }

    private fun upgradeToVersion7(db: SQLiteDatabase) {
        try {
            // Check if categories table exists
            val cursor = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='$TABLE_CATEGORIES'",
                null
            )
            val tableExists = cursor.use { it.moveToFirst() }
            if (!tableExists) {
                db.execSQL(
                    """
                    CREATE TABLE $TABLE_CATEGORIES (
                        $COL_CATEGORY_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        $COL_CATEGORY_NAME TEXT NOT NULL UNIQUE,
                        $COL_CATEGORY_ICON TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                val defaults = listOf(
                    "Food" to "🍔",
                    "Transport" to "🚗",
                    "Health" to "💊",
                    "Shopping" to "🛒",
                    "Entertainment" to "🎬",
                    "Other" to "📦"
                )
                for ((name, icon) in defaults) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO $TABLE_CATEGORIES ($COL_CATEGORY_NAME, $COL_CATEGORY_ICON) VALUES ('$name', '$icon')"
                    )
                }
            }

            // Add category column to expenses if missing
            if (!columnExists(db, TABLE_EXPENSES, COL_EXPENSE_CATEGORY_ID)) {
                db.execSQL("ALTER TABLE $TABLE_EXPENSES ADD COLUMN $COL_EXPENSE_CATEGORY_ID INTEGER DEFAULT 1")
            }
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v7", e)
            throw e
        }
    }

    private fun upgradeToVersion8(db: SQLiteDatabase) {
        try {
            if (!columnExists(db, TABLE_USERS, COL_DISPLAY_NAME)) {
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_DISPLAY_NAME TEXT NOT NULL DEFAULT ''")
            }
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v8", e)
            throw e
        }
    }

    private fun upgradeToVersion9(db: SQLiteDatabase) {
        try {
            // Safely recreate expenses table with foreign key
            val oldTableName = "${TABLE_EXPENSES}_old"

            // Check if we need to migrate
            val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_EXPENSES", null)
            val hasData = cursor.use { it.moveToFirst() && it.getInt(0) > 0 }

            if (hasData) {
                db.execSQL("ALTER TABLE $TABLE_EXPENSES RENAME TO $oldTableName")

                db.execSQL(
                    """
                    CREATE TABLE $TABLE_EXPENSES (
                        $COL_EXPENSE_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        $COL_AMOUNT REAL NOT NULL,
                        $COL_DESCRIPTION TEXT NOT NULL,
                        $COL_EXPENSE_CATEGORY_ID INTEGER NOT NULL,
                        $COL_DATE TEXT NOT NULL,
                        $COL_START_TIME TEXT NOT NULL,
                        $COL_END_TIME TEXT NOT NULL,
                        $COL_IMAGE_URI TEXT,
                        FOREIGN KEY ($COL_EXPENSE_CATEGORY_ID)
                        REFERENCES $TABLE_CATEGORIES($COL_CATEGORY_ID)
                        ON DELETE SET DEFAULT
                    )
                    """.trimIndent()
                )

                // Copy data back, handling potential column mismatches
                db.execSQL(
                    """
                    INSERT INTO $TABLE_EXPENSES (
                        $COL_EXPENSE_ID, $COL_AMOUNT, $COL_DESCRIPTION, 
                        $COL_EXPENSE_CATEGORY_ID, $COL_DATE, $COL_START_TIME, 
                        $COL_END_TIME, $COL_IMAGE_URI
                    )
                    SELECT 
                        $COL_EXPENSE_ID, $COL_AMOUNT, $COL_DESCRIPTION,
                        COALESCE($COL_EXPENSE_CATEGORY_ID, 1), $COL_DATE, $COL_START_TIME,
                        $COL_END_TIME, $COL_IMAGE_URI
                    FROM $oldTableName
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE $oldTableName")
            }
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v9", e)
            throw e
        }
    }

    private fun upgradeToVersion10(db: SQLiteDatabase) {
        try {
            val cursor = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='$TABLE_POINTS_HISTORY'",
                null
            )
            val tableExists = cursor.use { it.moveToFirst() }
            if (!tableExists) {
                db.execSQL(
                    """
                    CREATE TABLE $TABLE_POINTS_HISTORY (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        $COL_USER_ID INTEGER NOT NULL,
                        $COL_POINTS_EARNED INTEGER NOT NULL,
                        $COL_TIER TEXT NOT NULL,
                        $COL_MONTH INTEGER NOT NULL,
                        $COL_YEAR INTEGER NOT NULL,
                        $COL_DATE_EARNED INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v10", e)
            throw e
        }
    }

    private fun upgradeToVersion11(db: SQLiteDatabase) {
        try {
            // Add achievement_id column to prevent double-counting
            if (!columnExists(db, TABLE_POINTS_HISTORY, COL_ACHIEVEMENT_ID)) {
                db.execSQL("ALTER TABLE $TABLE_POINTS_HISTORY ADD COLUMN $COL_ACHIEVEMENT_ID TEXT")
            }

            // Add unique constraint to prevent duplicates
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_points ON $TABLE_POINTS_HISTORY " +
                        "($COL_USER_ID, $COL_MONTH, $COL_YEAR, $COL_ACHIEVEMENT_ID)"
            )
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error in upgrade to v11", e)
            throw e
        }
    }
}