package com.spendid.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.spendid.app.data.repository.CategoryRepository
import com.spendid.app.data.model.Expense
import com.spendid.app.R
import com.spendid.app.util.ReceiptImageStore

class ExpenseAdapter(
    private val list: MutableList<Expense>,
    private val categoryRepository: CategoryRepository,
    private val onDelete: (Expense, Int) -> Unit
) : RecyclerView.Adapter<ExpenseAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.expenseTitle)
        val meta: TextView = view.findViewById(R.id.expenseMeta)
        val amount: TextView = view.findViewById(R.id.expenseAmount)
        val dateTime: TextView = view.findViewById(R.id.tvDateTime)
        val image: ImageView = view.findViewById(R.id.imgExpense)
        val deleteButton: ImageView = view.findViewById(R.id.deleteButton)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_recent_expense, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = list[position]

        val category = categoryRepository.getCategoryById(item.categoryId)
        val categoryName = category?.name ?: "Unknown"
        val categoryIcon = category?.icon ?: "📦"

        holder.title.text = item.description
        holder.meta.text = "$categoryIcon $categoryName • ${item.date}"
        holder.amount.text = "R ${"%.2f".format(item.amount)}"
        holder.dateTime.text = "${item.date} | ${item.time}"

        // Resolve receipt image — file path (new) or content URI (legacy)
        val stored = item.imageUri
        if (!stored.isNullOrEmpty() && ReceiptImageStore.exists(stored)) {
            try {
                holder.image.setImageURI(ReceiptImageStore.toDisplayUri(stored))
            } catch (e: Exception) {
                holder.image.setImageResource(android.R.drawable.ic_menu_gallery)
            }
        } else {
            holder.image.setImageResource(android.R.drawable.ic_menu_gallery)
        }
        holder.image.visibility = View.VISIBLE

        holder.deleteButton.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onDelete(item, pos)
        }
    }

    override fun getItemCount(): Int = list.size
}