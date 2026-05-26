// com/spendid/app/util/PersonalizedMessageGenerator.kt
package com.spendid.app.util

class PersonalizedMessageGenerator {

    data class PersonalizedMessages(
        val warningTitle: String,
        val warningMessage: String,
        val exceededTitle: String,
        val exceededMessage: String,
        val encouragementTitle: String,
        val encouragementMessage: String,
        val achievementTitle: String,
        val achievementMessage: String,
        val reminderTitle: String,
        val reminderMessage: String
    )

    fun generateMessages(financialGoal: String, spendingHabit: String): PersonalizedMessages {
        val goalContext = getGoalContext(financialGoal)
        val habitContext = getHabitContext(spendingHabit)

        return PersonalizedMessages(
            warningTitle = getWarningTitle(goalContext, habitContext),
            warningMessage = getWarningMessage(goalContext, habitContext),
            exceededTitle = getExceededTitle(goalContext, habitContext),
            exceededMessage = getExceededMessage(goalContext, habitContext),
            encouragementTitle = getEncouragementTitle(goalContext, habitContext),
            encouragementMessage = getEncouragementMessage(goalContext, habitContext),
            achievementTitle = getAchievementTitle(goalContext, habitContext),
            achievementMessage = getAchievementMessage(goalContext, habitContext),
            reminderTitle = getReminderTitle(goalContext, habitContext),
            reminderMessage = getReminderMessage(goalContext, habitContext)
        )
    }

    private fun getGoalContext(goal: String): String {
        return when (goal) {
            UserPreferencesManager.GOAL_SAVE_MONEY -> "saving"
            UserPreferencesManager.GOAL_TRACK_SPENDING -> "tracking"
            UserPreferencesManager.GOAL_REACH_GOAL -> "goal_crushing"
            UserPreferencesManager.GOAL_HOUSEHOLD -> "household"
            else -> "general"
        }
    }

    private fun getHabitContext(habit: String): String {
        return when (habit) {
            UserPreferencesManager.HABIT_DISCIPLINED -> "disciplined"
            UserPreferencesManager.HABIT_IN_CONTROL -> "in_control"
            UserPreferencesManager.HABIT_NEEDS_IMPROVEMENT -> "improving"
            UserPreferencesManager.HABIT_OVERSPEND -> "overspending"
            else -> "general"
        }
    }

    private fun getWarningTitle(goal: String, habit: String): String {
        return when (goal) {
            "saving" -> when (habit) {
                "disciplined" -> "Your savings cushion is getting thin! 🏦"
                "in_control" -> "Watch your savings rate 📉"
                "improving" -> "Don't let this derail your savings goal 💪"
                "overspending" -> "Your savings are at risk! ⚠️"
                else -> "Budget Alert: Approaching Limit"
            }
            "tracking" -> when (habit) {
                "disciplined" -> "Spending pattern alert 📊"
                "in_control" -> "Your spending is accelerating 🏃"
                "improving" -> "Let's review those expenses together 📝"
                "overspending" -> "Time to log everything carefully! 🔍"
                else -> "Budget Alert: Approaching Limit"
            }
            "goal_crushing" -> when (habit) {
                "disciplined" -> "Your financial goal needs attention 🎯"
                "in_control" -> "Goal progress check-in needed 📈"
                "improving" -> "Stay focused on your target! 🎯"
                "overspending" -> "Your goal is getting further away 🏃"
                else -> "Budget Alert: Approaching Limit"
            }
            "household" -> when (habit) {
                "disciplined" -> "Household budget getting tight 🏠"
                "in_control" -> "Family expenses are climbing 📈"
                "improving" -> "Let's protect the household budget 👨‍👩‍👧‍👦"
                "overspending" -> "Household spending needs attention! 🏠"
                else -> "Budget Alert: Approaching Limit"
            }
            else -> "Budget Alert: Approaching Limit ⚠️"
        }
    }

    private fun getWarningMessage(goal: String, habit: String): String {
        val context = when (goal) {
            "saving" -> "building your savings"
            "tracking" -> "keeping track of expenses"
            "goal_crushing" -> "reaching your financial milestone"
            "household" -> "managing your household budget"
            else -> "staying within your budget"
        }

        val habitAdvice = when (habit) {
            "disciplined" -> "You've been great so far, let's keep it that way!"
            "in_control" -> "A quick review can help you stay on track."
            "improving" -> "Remember why you started this journey."
            "overspending" -> "Small changes now prevent big problems later."
            else -> "Review your recent expenses to stay on track."
        }

        return "You're approaching your limit for $context. $habitAdvice"
    }

    private fun getExceededTitle(goal: String, habit: String): String {
        return when (goal) {
            "saving" -> when (habit) {
                "disciplined" -> "Savings plan interrupted! 😟"
                "in_control" -> "Savings mode: OFF 🚫"
                "improving" -> "Setback for your savings journey 🔄"
                "overspending" -> "Savings emergency! 🚨"
                else -> "Budget Exceeded!"
            }
            "tracking" -> when (habit) {
                "disciplined" -> "Spending overflow detected 📊"
                "in_control" -> "Budget boundary crossed 📈"
                "improving" -> "Time for a spending reset 🔄"
                "overspending" -> "Expense explosion! 💥"
                else -> "Budget Exceeded!"
            }
            "goal_crushing" -> when (habit) {
                "disciplined" -> "Goal temporarily off-track 🎯"
                "in_control" -> "Financial goal needs recalibration ⚖️"
                "improving" -> "Don't give up on your goal! 💪"
                "overspending" -> "Goal in danger zone! 🚨"
                else -> "Budget Exceeded!"
            }
            "household" -> when (habit) {
                "disciplined" -> "Household budget overflow 🏠"
                "in_control" -> "Family budget exceeded 👨‍👩‍👧‍👦"
                "improving" -> "Home economics need attention 🏡"
                "overspending" -> "Household spending crisis! 🚨"
                else -> "Budget Exceeded!"
            }
            else -> "Budget Exceeded! 🚨"
        }
    }

    private fun getExceededMessage(goal: String, habit: String): String {
        val goalMessage = when (goal) {
            "saving" -> "Your savings goal needs immediate attention"
            "tracking" -> "It's time to review every transaction carefully"
            "goal_crushing" -> "Let's get you back on track to crush that goal"
            "household" -> "Your household budget needs a reset"
            else -> "Your spending has exceeded your budget"
        }

        val habitMessage = when (habit) {
            "disciplined" -> "Even the best planners have off months. You'll bounce back!"
            "in_control" -> "This is unusual for you. Let's identify what happened."
            "improving" -> "Remember, progress isn't linear. Learn and adjust!"
            "overspending" -> "This is your wake-up call. Small changes start today."
            else -> "Time to review and adjust your spending habits."
        }

        return "$goalMessage. $habitMessage"
    }

    private fun getEncouragementTitle(goal: String, habit: String): String {
        return when (goal) {
            "saving" -> when (habit) {
                "disciplined" -> "Savings superstar! ⭐"
                "in_control" -> "Your savings are growing! 🌱"
                "improving" -> "Saving success story in the making! 📖"
                "overspending" -> "Look at you saving! 🎉"
                else -> "Great Job Saving!"
            }
            "tracking" -> when (habit) {
                "disciplined" -> "Tracking champion! 🏆"
                "in_control" -> "Your tracking is paying off! 📊"
                "improving" -> "You're becoming a tracking pro! 📈"
                "overspending" -> "Amazing progress in tracking! 🌟"
                else -> "Great Job Tracking!"
            }
            "goal_crushing" -> when (habit) {
                "disciplined" -> "Goal crusher in action! 💪"
                "in_control" -> "Financial goal getting closer! 🎯"
                "improving" -> "You're building momentum! 🚀"
                "overspending" -> "You're on your way to goal victory! 🏅"
                else -> "Great Progress!"
            }
            "household" -> when (habit) {
                "disciplined" -> "Household budget hero! 🦸"
                "in_control" -> "Family finances flourishing! 🏡"
                "improving" -> "Your home budget is looking great! ✨"
                "overspending" -> "Household spending under control! 🎊"
                else -> "Great Budget Management!"
            }
            else -> "Keep Up the Great Work! 💰"
        }
    }

    private fun getEncouragementMessage(goal: String, habit: String): String {
        val goalProgress = when (goal) {
            "saving" -> "Your savings are growing nicely"
            "tracking" -> "Your expense tracking is on point"
            "goal_crushing" -> "You're making excellent progress toward your goal"
            "household" -> "Your household budget is well-managed"
            else -> "You're doing great with your budget"
        }

        val habitPraise = when (habit) {
            "disciplined" -> "Your discipline is truly inspiring! Keep setting the bar high."
            "in_control" -> "You're showing great financial awareness. Well done!"
            "improving" -> "Look how far you've come! Your efforts are paying off."
            "overspending" -> "This is a huge win! You're breaking old patterns."
            else -> "Keep maintaining this positive momentum!"
        }

        return "$goalProgress. $habitPraise"
    }

    private fun getAchievementTitle(goal: String, habit: String): String {
        return when (goal) {
            "saving" -> "Savings Streak Achievement! 🏆"
            "tracking" -> "Tracking Master Achievement! ⭐"
            "goal_crushing" -> "Goal Progress Milestone! 🎯"
            "household" -> "Household Budget Champion! 🏡"
            else -> "Financial Achievement Unlocked! 🔓"
        }
    }

    private fun getAchievementMessage(goal: String, habit: String): String {
        val achievement = when (goal) {
            "saving" -> "You've been consistently saving"
            "tracking" -> "You've been diligently tracking expenses"
            "goal_crushing" -> "You've been steadily progressing toward your goal"
            "household" -> "You've been managing your household budget excellently"
            else -> "You've been staying under budget"
        }

        val celebration = when (habit) {
            "disciplined" -> "Your consistency is remarkable!"
            "in_control" -> "You're building unstoppable momentum!"
            "improving" -> "This is proof of your amazing progress!"
            "overspending" -> "You're transforming your financial habits!"
            else -> "Keep this amazing streak going!"
        }

        return "$achievement. $celebration"
    }

    private fun getReminderTitle(goal: String, habit: String): String {
        return when (goal) {
            "saving" -> "Time to Log Your Savings 💰"
            "tracking" -> "Track Today's Expenses 📝"
            "goal_crushing" -> "Stay on Target! 🎯"
            "household" -> "Update Household Budget 🏠"
            else -> "Don't Forget to Track!"
        }
    }

    private fun getReminderMessage(goal: String, habit: String): String {
        val messages = when (goal) {
            "saving" -> listOf(
                "Every dollar logged is a step toward financial freedom! 💪",
                "Your future self will thank you for tracking today 📅",
                "Small savings add up to big dreams 🌟",
                "Keep building that safety net! 🏦"
            )
            "tracking" -> listOf(
                "Knowledge is power - track those expenses! 📊",
                "You can't improve what you don't measure 📏",
                "Stay aware, stay in control 🧠",
                "Every receipt tells a story of your journey 📖"
            )
            "goal_crushing" -> listOf(
                "Your financial goal is waiting - keep pushing! 🚀",
                "Champions track their progress daily 🏆",
                "Today's tracking = tomorrow's achievement 🎯",
                "You're one step closer to your goal! 👣"
            )
            "household" -> listOf(
                "A well-tracked home is a happy home 🏡",
                "Family finances thrive with daily attention 👨‍👩‍👧‍👦",
                "Your household budget thanks you! 🙏",
                "Smart tracking = smart household decisions 🧮"
            )
            else -> listOf(
                "Don't forget to log your expenses today! 📝",
                "Every penny counts! Track your spending now 💰",
                "Stay on top of your finances! 📊",
                "A few seconds of tracking saves hours of worry ⏰"
            )
        }

        return messages.random()
    }
}