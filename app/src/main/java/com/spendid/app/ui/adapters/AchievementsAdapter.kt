package com.spendid.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.spendid.app.R
import com.spendid.app.util.GamificationManager

class AchievementsAdapter(
    private val achievements: List<GamificationManager.Achievement>
) : RecyclerView.Adapter<AchievementsAdapter.AchievementViewHolder>() {

    class AchievementViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvIcon: TextView = itemView.findViewById(R.id.tvAchievementIcon)
        val tvTitle: TextView = itemView.findViewById(R.id.tvAchievementTitle)
        val tvDescription: TextView = itemView.findViewById(R.id.tvAchievementDescription)
        val tvPoints: TextView = itemView.findViewById(R.id.tvAchievementPoints)
        val progressBar: ProgressBar = itemView.findViewById(R.id.progressAchievement)
        val tvUnlockedDate: TextView = itemView.findViewById(R.id.tvUnlockedDate)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AchievementViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_achievement, parent, false)
        return AchievementViewHolder(view)
    }

    override fun onBindViewHolder(holder: AchievementViewHolder, position: Int) {
        val achievement = achievements[position]

        holder.tvIcon.text = achievement.icon
        holder.tvTitle.text = achievement.title
        holder.tvDescription.text = achievement.description
        holder.tvPoints.text = "+${achievement.points} pts"
        holder.progressBar.progress = (achievement.progress * 100).toInt()

        if (achievement.unlocked) {
            holder.itemView.alpha = 1.0f
            holder.tvUnlockedDate.visibility = View.VISIBLE
            holder.tvUnlockedDate.text = "Unlocked: ${achievement.dateUnlocked}"
            holder.progressBar.progressDrawable = ContextCompat.getDrawable(
                holder.itemView.context,
                R.drawable.progress_achievement_unlocked
            )
        } else {
            holder.itemView.alpha = 0.6f
            holder.tvUnlockedDate.visibility = View.GONE
            holder.progressBar.progressDrawable = ContextCompat.getDrawable(
                holder.itemView.context,
                R.drawable.progress_achievement_locked
            )
        }
    }

    override fun getItemCount() = achievements.size
}