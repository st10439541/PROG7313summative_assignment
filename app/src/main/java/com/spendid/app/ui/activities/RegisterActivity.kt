package com.spendid.app.ui.activities

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast // IMPORT ADDED
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.R
import com.spendid.app.data.repository.UserRepository
import com.spendid.app.data.sync.FirebaseSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RegisterActivity : AppCompatActivity() {

    private lateinit var usernameLayout: TextInputLayout
    private lateinit var passwordLayout: TextInputLayout
    private lateinit var confirmPasswordLayout: TextInputLayout
    private lateinit var usernameInput: TextInputEditText
    private lateinit var passwordInput: TextInputEditText
    private lateinit var confirmPasswordInput: TextInputEditText

    private lateinit var strengthMeter: View
    private lateinit var strengthBar1: View
    private lateinit var strengthBar2: View
    private lateinit var strengthBar3: View
    private lateinit var strengthBar4: View
    private lateinit var strengthLabel: TextView

    // Refactored buttons to properties to handle loading toggles easily
    private lateinit var btnBack: MaterialButton
    private lateinit var btnGoToLogin: MaterialButton
    private lateinit var btnCreateAccount: MaterialButton

    private val repository by lazy { UserRepository(DatabaseHelper.getInstance(this)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        usernameLayout = findViewById(R.id.usernameLayout)
        passwordLayout = findViewById(R.id.passwordLayout)
        confirmPasswordLayout = findViewById(R.id.confirmPasswordLayout)

        usernameInput = findViewById(R.id.usernameInput)
        passwordInput = findViewById(R.id.passwordInput)
        confirmPasswordInput = findViewById(R.id.confirmPasswordInput)

        strengthMeter = findViewById(R.id.strengthMeter)
        strengthBar1 = findViewById(R.id.strengthBar1)
        strengthBar2 = findViewById(R.id.strengthBar2)
        strengthBar3 = findViewById(R.id.strengthBar3)
        strengthBar4 = findViewById(R.id.strengthBar4)
        strengthLabel = findViewById(R.id.strengthLabel)

        btnBack = findViewById(R.id.btnBack)
        btnGoToLogin = findViewById(R.id.btnGoToLogin)
        btnCreateAccount = findViewById(R.id.btnCreateAccount)

        passwordInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                updateStrengthMeter(s.toString())
            }

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {}
        })

        btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        btnGoToLogin.setOnClickListener {
            goToLogin()
        }

        btnCreateAccount.setOnClickListener {
            attemptRegister()
        }
    }

    private fun goToLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    /**
     * Toggles interaction controls to prevent button-spamming / multi-submitting
     * during ongoing async network or local operations.
     */
    private fun setLoadingState(isLoading: Boolean) {
        btnCreateAccount.isEnabled = !isLoading
        btnGoToLogin.isEnabled = !isLoading
        btnBack.isEnabled = !isLoading
        btnCreateAccount.text = if (isLoading) "Creating Account..." else "Create Account"

        // Softly fade background inputs during a working state to look professional
        val alphaValue = if (isLoading) 0.5f else 1.0f
        usernameLayout.alpha = alphaValue
        passwordLayout.alpha = alphaValue
        confirmPasswordLayout.alpha = alphaValue
    }

    private fun attemptRegister() {
        usernameLayout.error = null
        passwordLayout.error = null
        confirmPasswordLayout.error = null

        val username = usernameInput.text.toString().trim()
        val password = passwordInput.text.toString()
        val confirmPassword = confirmPasswordInput.text.toString()

        val usernameRegex = "^[a-zA-Z0-9._]{3,15}$".toRegex()

        if (username.isEmpty()) {
            usernameLayout.error = "Please choose a username"
            return
        }

        if (!username.matches(usernameRegex)) {
            usernameLayout.error = "Username must be 3-15 characters and contain only letters, numbers, dots, or underscores"
            return
        }

        if (password.length < 6) {
            passwordLayout.error = "Password too short"
            return
        }

        if (password != confirmPassword) {
            confirmPasswordLayout.error = "Passwords do not match"
            return
        }

        // Pass validations -> Lock UI interactions down
        setLoadingState(true)

        lifecycleScope.launch {
            val exists = withContext(Dispatchers.IO) {
                repository.usernameExists(username)
            }

            if (exists > 0) {
                usernameLayout.error = "Username already taken"
                setLoadingState(false) // Unlock UI on error
                return@launch
            }

            val localInsertSuccess = withContext(Dispatchers.IO) {
                try {
                    val result = repository.insertUser(username, password)
                    result != -1L
                } catch (e: Exception) {
                    e.printStackTrace()
                    false
                }
            }

            if (localInsertSuccess) {
                val fakeEmail = "$username@spendid.local"

                // FIREBASE AUTH REGISTRATION
                FirebaseAuth.getInstance()
                    .createUserWithEmailAndPassword(fakeEmail, password)
                    .addOnSuccessListener {
                        try {
                            FirebaseSyncManager(this@RegisterActivity)
                                .pushUserProfile(
                                    displayName = username,
                                    financialGoal = "",
                                    spendingHabit = "",
                                    budgetAlerts = true,
                                    dailyReminder = true,
                                    badgeNotifications = false,
                                    tutorialCompleted = false
                                )
                        } catch (e: Exception) {
                            Log.e("FirebaseSync", "Profile sync failed", e)
                        }

                        Toast.makeText(this@RegisterActivity, "Account successfully created!", Toast.LENGTH_SHORT).show()

                        val intent = Intent(this@RegisterActivity, LoginActivity::class.java)
                        startActivity(intent)
                        finish()
                    }
                    .addOnFailureListener { exception ->
                        Log.w("Auth", "Firebase register failed: ${exception.message}")
                        usernameLayout.error = "Registration failed: ${exception.localizedMessage}"

                        // Critical connection error fallback handling UI
                        Toast.makeText(this@RegisterActivity, "Network Error: Failed to sync profile online.", Toast.LENGTH_LONG).show()
                        setLoadingState(false) // Unlock UI on error
                    }
            } else {
                usernameLayout.error = "An error occurred while saving your account"
                setLoadingState(false) // Unlock UI on error
            }
        }
    }

    private fun updateStrengthMeter(password: String) {
        if (password.isEmpty()) {
            strengthMeter.visibility = View.GONE
            return
        }

        strengthMeter.visibility = View.VISIBLE

        val score = calculateStrength(password)

        val red = getColor(R.color.red)
        val orange = getColor(R.color.terracotta)
        val green = getColor(R.color.forest)
        val gray = getColor(R.color.linen)

        val bars = listOf(
            strengthBar1,
            strengthBar2,
            strengthBar3,
            strengthBar4
        )

        bars.forEach {
            it.setBackgroundColor(gray)
        }

        when (score) {
            1 -> {
                bars[0].setBackgroundColor(red)
                strengthLabel.text = "Weak"
                strengthLabel.setTextColor(red)
            }

            2 -> {
                bars[0].setBackgroundColor(red)
                bars[1].setBackgroundColor(orange)
                strengthLabel.text = "Fair"
                strengthLabel.setTextColor(orange)
            }

            3 -> {
                bars[0].setBackgroundColor(red)
                bars[1].setBackgroundColor(orange)
                bars[2].setBackgroundColor(green)
                strengthLabel.text = "Good"
                strengthLabel.setTextColor(green)
            }

            4 -> {
                bars[0].setBackgroundColor(red)
                bars[1].setBackgroundColor(orange)
                bars[2].setBackgroundColor(green)
                bars[3].setBackgroundColor(green)
                strengthLabel.text = "Strong"
                strengthLabel.setTextColor(green)
            }
        }
    }

    private fun calculateStrength(password: String): Int {
        var score = 0

        if (password.length >= 1) score++
        if (password.length >= 6) score++
        if (password.length >= 10) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++

        return score.coerceAtMost(4)
    }
}