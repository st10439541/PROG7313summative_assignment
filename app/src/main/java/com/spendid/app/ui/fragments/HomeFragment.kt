package com.spendid.app.ui.fragments

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.spendid.app.data.repository.BudgetRepository
import com.spendid.app.data.repository.CategoryRepository
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Budget
import com.spendid.app.data.model.Expense
import com.spendid.app.data.repository.ExpenseRepository
import com.spendid.app.R
import com.spendid.app.ui.activities.MainActivity
import com.spendid.app.ui.activities.SetBudgetActivity
import com.spendid.app.util.ReceiptImageStore
import com.spendid.app.util.UserPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HomeFragment : Fragment() {

    private lateinit var recentExpensesContainer: LinearLayout
    private lateinit var expenseRepository: ExpenseRepository
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var userPrefs: UserPreferencesManager

    companion object {
        // Kept for source-level compatibility with old callers. The argument
        // is ignored — display name is read from UserPreferencesManager so
        // it survives relaunches and reflects edits made on the Profile tab.
        fun newInstance(username: String): HomeFragment {
            val fragment = HomeFragment()
            fragment.arguments = Bundle().apply { putString("USERNAME", username) }
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dbHelper = DatabaseHelper.getInstance(requireContext())
        expenseRepository = ExpenseRepository(dbHelper)
        budgetRepository = BudgetRepository(dbHelper)
        categoryRepository = CategoryRepository(dbHelper)
        userPrefs = UserPreferencesManager(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.activity_dashboard, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recentExpensesContainer = view.findViewById(R.id.recentExpensesContainer)

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 0..11 -> "Good morning ✦"
            in 12..16 -> "Good afternoon ✦"
            else -> "Good evening ✦"
        }
        view.findViewById<TextView>(R.id.greetingText).text = greeting

        view.findViewById<TextView>(R.id.currentDate).text =
            "📅 ${SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())}"

        view.findViewById<MaterialButton>(R.id.btnViewReport).setOnClickListener {
            (activity as? MainActivity)?.navigateToReports()
        }

        view.findViewById<MaterialButton>(R.id.btnSetGoals).setOnClickListener {
            startActivity(Intent(requireContext(), SetBudgetActivity::class.java))
        }

        view.findViewById<TextView>(R.id.btnViewAll).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.contentContainer, ExpensesFragment())
                .addToBackStack(null)
                .commit()
        }

        refreshDisplayName()
        loadRecentExpenses()
        loadBudgetData()
    }

    override fun onResume() {
        super.onResume()
        // Pull the latest display name in case the user just edited it on Profile.
        refreshDisplayName()
        loadRecentExpenses()
        loadBudgetData()
    }

    private fun refreshDisplayName() {
        view?.findViewById<TextView>(R.id.userName)?.text = userPrefs.getDisplayName()
    }

    private fun loadRecentExpenses() {
        lifecycleScope.launch {
            val recentExpenses = withContext(Dispatchers.IO) {
                expenseRepository.getAllExpenses().take(5)
            }
            if (!isAdded || view == null) return@launch

            if (recentExpenses.isEmpty()) showEmptyState()
            else displayExpenses(recentExpenses)
        }
    }

    private fun displayExpenses(expenses: List<Expense>) {
        recentExpensesContainer.removeAllViews()
        expenses.forEach { recentExpensesContainer.addView(createExpenseItemView(it)) }
    }

    private fun createExpenseItemView(expense: Expense): View {
        val inflater = LayoutInflater.from(requireContext())
        val view = inflater.inflate(R.layout.item_recent_expense, recentExpensesContainer, false)

        val imgExpense = view.findViewById<ImageView>(R.id.imgExpense)
        val title = view.findViewById<TextView>(R.id.expenseTitle)
        val meta = view.findViewById<TextView>(R.id.expenseMeta)
        val amount = view.findViewById<TextView>(R.id.expenseAmount)
        val dateTime = view.findViewById<TextView>(R.id.tvDateTime)
        val deleteBtn = view.findViewById<ImageView>(R.id.deleteButton)

        val category = categoryRepository.getCategoryById(expense.categoryId)
        val categoryName = category?.name ?: "Unknown"

        title.text = expense.description
        meta.text = "$categoryName • ${formatDate(expense.date)}"
        amount.text = "R ${"%.2f".format(expense.amount)}"
        dateTime.text = "${expense.date} | ${expense.time}"

        val stored = expense.imageUri
        if (!stored.isNullOrEmpty() && ReceiptImageStore.exists(stored)) {
            try {
                imgExpense.setImageURI(ReceiptImageStore.toDisplayUri(stored))
            } catch (e: Exception) {
                imgExpense.setImageResource(android.R.drawable.ic_menu_gallery)
            }
        } else {
            imgExpense.setImageResource(android.R.drawable.ic_menu_gallery)
        }

        deleteBtn.setOnClickListener {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { expenseRepository.deleteExpense(expense.id) }
                loadRecentExpenses()
                loadBudgetData()
            }
        }

        return view
    }

    private fun formatDate(dateString: String): String = try {
        val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val outputFormat = SimpleDateFormat("MMM dd", Locale.getDefault())
        inputFormat.parse(dateString)?.let { outputFormat.format(it) } ?: dateString
    } catch (e: Exception) { dateString }

    private fun showEmptyState() {
        recentExpensesContainer.removeAllViews()
        val emptyView = TextView(requireContext()).apply {
            text = "No expenses yet.\nTap + to add your first expense!"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setTextColor(ContextCompat.getColor(requireContext(), R.color.brown_light))
        }
        recentExpensesContainer.addView(emptyView)
    }

    private fun loadBudgetData() {
        lifecycleScope.launch {
            data class Snapshot(val budget: Budget?, val monthlyTotal: Double)

            val snapshot = withContext(Dispatchers.IO) {
                val expenses = expenseRepository.getAllExpenses()
                val currentBudget = budgetRepository.getCurrentBudget()

                val calendar = Calendar.getInstance()
                val currentMonth = calendar.get(Calendar.MONTH)
                val currentYear = calendar.get(Calendar.YEAR)
                val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

                val monthlyTotal = expenses.filter { expense ->
                    try {
                        val date = parser.parse(expense.date) ?: return@filter false
                        val cal = Calendar.getInstance().apply { time = date }
                        cal.get(Calendar.MONTH) == currentMonth &&
                                cal.get(Calendar.YEAR) == currentYear
                    } catch (e: Exception) { false }
                }.sumOf { it.amount }

                Snapshot(currentBudget, monthlyTotal)
            }

            if (!isAdded || view == null) return@launch

            val currentBudget = snapshot.budget
            val monthlyTotal = snapshot.monthlyTotal
            val budgetAmount = currentBudget?.amount ?: 6000.0

            val spentAmount = view?.findViewById<TextView>(R.id.spentAmount)
            val progressBar = view?.findViewById<ProgressBar>(R.id.budgetProgress)
            val percentageText = view?.findViewById<TextView>(R.id.maxGoalPercentage)
            val minGoalText = view?.findViewById<TextView>(R.id.minGoal)
            val maxGoalText = view?.findViewById<TextView>(R.id.maxGoal)

            spentAmount?.text = "R ${"%.2f".format(monthlyTotal)}"

            val percentage = if (budgetAmount > 0) (monthlyTotal / budgetAmount) * 100 else 0.0
            progressBar?.progress = percentage.toInt()
            percentageText?.text = "${percentage.toInt()}%"

            val minGoal = currentBudget?.minGoal
            val maxGoal = currentBudget?.maxGoal

            minGoalText?.text = if (minGoal != null && minGoal > 0)
                "Min R${"%.0f".format(minGoal)}" else "Set a goal"

            maxGoalText?.text = if (maxGoal != null && maxGoal > 0)
                "Max R${"%.0f".format(maxGoal)}" else "Max R${"%.0f".format(budgetAmount)}"

            val color = when {
                percentage >= 100 -> R.color.red
                percentage >= 80 -> R.color.terracotta
                else -> R.color.bark
            }
            spentAmount?.setTextColor(ContextCompat.getColor(requireContext(), color))
        }
    }
}