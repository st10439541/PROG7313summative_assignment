package com.spendid.app.ui.activities

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.spendid.app.R
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.UserRepository
import com.spendid.app.data.sync.FirebaseSyncManager
import com.spendid.app.util.UserPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoginActivity : AppCompatActivity() {

    private lateinit var usernameLayout: TextInputLayout
    private lateinit var passwordLayout: TextInputLayout
    private lateinit var usernameInput: TextInputEditText
    private lateinit var passwordInput: TextInputEditText

    private val repository by lazy {
        UserRepository(DatabaseHelper.getInstance(this))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        usernameLayout = findViewById(R.id.usernameLayout)
        passwordLayout = findViewById(R.id.passwordLayout)
        usernameInput = findViewById(R.id.usernameInput)
        passwordInput = findViewById(R.id.passwordInput)

        findViewById<MaterialButton>(R.id.btnGoToRegister).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
            finish()
        }

        findViewById<MaterialButton>(R.id.btnLogin).setOnClickListener {
            attemptLogin()
        }
    }

    private fun attemptLogin() {

        usernameLayout.error = null
        passwordLayout.error = null

        val username = usernameInput.text.toString().trim()
        val password = passwordInput.text.toString()

        if (username.isEmpty()) {
            usernameLayout.error = "Please enter your username"
            return
        }

        if (password.isEmpty()) {
            passwordLayout.error = "Please enter your password"
            return
        }

        lifecycleScope.launch {

            val user = withContext(Dispatchers.IO) {
                repository.login(username, password)
            }

            if (user != null) {

                println("LOGIN SUCCESS: ${user.username}")

                // Mark the user as logged in so notifications and gamification
                // actually have a user context to operate against.
                val prefs = UserPreferencesManager(this@LoginActivity)
                prefs.setCurrentUserId(user.id)
                prefs.setLoggedIn(true)
                prefs.setTutorialCompleted(user.tutorialCompleted)

                // ==================================================
                // FIREBASE LOGIN + PULL SYNC
                // ==================================================
                val fakeEmail = "${user.username}@spendid.local"

                FirebaseAuth.getInstance()
                    .signInWithEmailAndPassword(fakeEmail, password)
                    .addOnSuccessListener {

                        FirebaseSyncManager(this@LoginActivity)
                            .pullAllOnLogin {

                                Log.d(
                                    "Sync",
                                    "Pull on login complete"
                                )
                            }
                    }
                    .addOnFailureListener {

                        Log.w(
                            "Auth",
                            "Firebase login failed (offline ok): ${it.message}"
                        )
                    }

                val intent = if (user.tutorialCompleted) {
                    Intent(this@LoginActivity, MainActivity::class.java)
                } else {
                    Intent(this@LoginActivity, TutorialActivity::class.java)
                }

                intent.putExtra("USER_ID", user.id)
                intent.putExtra("USERNAME", user.username)

                startActivity(intent)
                finish()

            } else {

                passwordLayout.error = "Invalid username or password"
            }
        }
    }
}