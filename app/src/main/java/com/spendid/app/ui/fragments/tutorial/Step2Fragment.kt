package com.spendid.app.ui.fragments.tutorial

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.spendid.app.R

class Step2Fragment : Fragment() {

    private var selectedGoalId = R.id.cardSaveMoney
    private var selectedGoal = "Save more money"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_tutorial_step2, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val cards = listOf(
            view.findViewById<CardView>(R.id.cardSaveMoney),
            view.findViewById<CardView>(R.id.cardTrackSpending),
            view.findViewById<CardView>(R.id.cardReachGoal),
            view.findViewById<CardView>(R.id.cardHousehold)
        )

        cards.forEach { card ->
            card.setOnClickListener {
                updateSelection(card.id)
                selectedGoal = when (card.id) {
                    R.id.cardSaveMoney -> "Save more money"
                    R.id.cardTrackSpending -> "Track my spending"
                    R.id.cardReachGoal -> "Reach a financial goal"
                    R.id.cardHousehold -> "Manage household budget"
                    else -> "Save more money"
                }
            }
        }
    }

    private fun updateSelection(selectedId: Int) {
        selectedGoalId = selectedId
        val cards = listOf(
            requireView().findViewById<CardView>(R.id.cardSaveMoney),
            requireView().findViewById<CardView>(R.id.cardTrackSpending),
            requireView().findViewById<CardView>(R.id.cardReachGoal),
            requireView().findViewById<CardView>(R.id.cardHousehold)
        )
        cards.forEach { card ->
            if (card.id == selectedId) {
                card.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_card_option_selected)
            } else {
                card.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_card_option_unselected)
            }
        }
    }

    fun getSelectedGoal(): String = selectedGoal
}