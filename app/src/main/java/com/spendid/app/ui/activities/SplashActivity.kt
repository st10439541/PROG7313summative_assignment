package com.spendid.app.ui.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import com.spendid.app.R
import com.spendid.app.util.UserPreferencesManager

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val userPrefs = UserPreferencesManager(this)

        // Check if user is already logged in
        if (userPrefs.isLoggedIn()) {
            // User is logged in - go directly to MainActivity
            val userId = userPrefs.getCurrentUserId()
            val intent = Intent(this, MainActivity::class.java).apply {
                putExtra("USER_ID", userId)
                putExtra("USERNAME", userPrefs.getDisplayName())
            }
            startActivity(intent)
            finish()
            return
        }

        // First-time user - show registration/login options
        findViewById<Button>(R.id.btnGetStarted).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
            finish()
        }

        findViewById<Button>(R.id.btnGoToLogin).setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }
}