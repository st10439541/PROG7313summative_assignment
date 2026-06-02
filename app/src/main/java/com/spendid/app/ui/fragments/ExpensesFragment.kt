package com.spendid.app.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.spendid.app.data.repository.CategoryRepository
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.model.Expense
import com.spendid.app.ui.adapters.ExpenseAdapter
import com.spendid.app.data.repository.ExpenseRepository
import com.spendid.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExpensesFragment : Fragment() {

    private val expenseRepository by lazy {
        ExpenseRepository(DatabaseHelper.getInstance(requireContext()), requireContext())
    }

    private val categoryRepository by lazy {
        CategoryRepository(DatabaseHelper.getInstance(requireContext()), requireContext())
    }

    private var allExpenses: MutableList<Expense> = mutableListOf()

    private lateinit var adapter: ExpenseAdapter
    private lateinit var recycler: RecyclerView
    private lateinit var tvTotal: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.activity_expense_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recycler = view.findViewById(R.id.recyclerExpenses)
        recycler.layoutManager = LinearLayoutManager(requireContext())

        tvTotal = view.findViewById(R.id.tvTotalExpenses)

        // Adapter with empty list — populated when DB read completes
        adapter = ExpenseAdapter(allExpenses, categoryRepository) { expense, position ->
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    expenseRepository.deleteExpense(expense.id)
                }
                if (position < allExpenses.size) {
                    allExpenses.removeAt(position)
                    adapter.notifyItemRemoved(position)
                    updateTotal()
                }
            }
        }
        recycler.adapter = adapter

        val tvDate = view.findViewById<TextView>(R.id.tvDate)
        val sdf = SimpleDateFormat("📅 MMMM yyyy", Locale.getDefault())
        tvDate.text = sdf.format(Date())

        loadExpenses()
    }

    override fun onResume() {
        super.onResume()
        loadExpenses()
    }

    private fun loadExpenses() {
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                expenseRepository.getAllExpenses()
            }
            if (!isAdded) return@launch

            allExpenses.clear()
            allExpenses.addAll(loaded)
            adapter.notifyDataSetChanged()
            updateTotal()
        }
    }

    private fun updateTotal() {
        val total = allExpenses.sumOf { it.amount }
        tvTotal.text = "R %.2f".format(total)
    }
}