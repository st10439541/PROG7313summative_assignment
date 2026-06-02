package com.spendid.app.data.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {

        const val DATABASE_NAME = "spendid.db"

        // FIX: bumped version from 9 -> 10
        const val DATABASE_VERSION = 10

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
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)

        if (!db.isReadOnly) {
            db.execSQL("PRAGMA foreign_keys=ON;")
        }
    }

    override fun onCreate(db: SQLiteDatabase) {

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

        // =====================================================
        // FIX ADDED: CREATE points_history TABLE
        // =====================================================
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

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {

        if (oldVersion < 5) {
            try {
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_FINANCIAL_GOAL TEXT DEFAULT ''")
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_SPENDING_HABIT TEXT DEFAULT ''")
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_BUDGET_ALERTS INTEGER DEFAULT 1")
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_DAILY_REMINDER INTEGER DEFAULT 1")
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_BADGE_NOTIFICATIONS INTEGER DEFAULT 0")
                db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN $COL_DARK_MODE INTEGER DEFAULT 0")
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (oldVersion < 6) {
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS $TABLE_BUDGET (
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
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (oldVersion < 7) {
            try {

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS $TABLE_CATEGORIES (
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

                try {
                    db.execSQL(
                        "ALTER TABLE $TABLE_EXPENSES ADD COLUMN $COL_EXPENSE_CATEGORY_ID INTEGER DEFAULT 1"
                    )
                } catch (_: Exception) {
                }

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (oldVersion < 8) {
            try {
                db.execSQL(
                    "ALTER TABLE $TABLE_USERS ADD COLUMN $COL_DISPLAY_NAME TEXT NOT NULL DEFAULT ''"
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (oldVersion < 9) {
            try {

                db.execSQL(
                    "ALTER TABLE $TABLE_EXPENSES RENAME TO ${TABLE_EXPENSES}_old"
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
                    INSERT INTO $TABLE_EXPENSES (
                        $COL_EXPENSE_ID,
                        $COL_AMOUNT,
                        $COL_DESCRIPTION,
                        $COL_EXPENSE_CATEGORY_ID,
                        $COL_DATE,
                        $COL_START_TIME,
                        $COL_END_TIME,
                        $COL_IMAGE_URI
                    )
                    SELECT
                        $COL_EXPENSE_ID,
                        $COL_AMOUNT,
                        $COL_DESCRIPTION,
                        $COL_EXPENSE_CATEGORY_ID,
                        $COL_DATE,
                        $COL_START_TIME,
                        $COL_END_TIME,
                        $COL_IMAGE_URI
                    FROM ${TABLE_EXPENSES}_old
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE ${TABLE_EXPENSES}_old")

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // =====================================================
        // FIX ADDED: Upgrade existing installs to add points_history
        // =====================================================
        if (oldVersion < 10) {
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS $TABLE_POINTS_HISTORY (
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
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}