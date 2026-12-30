package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.core.configureAppCheck
import com.example.notifications.ReminderScheduler
import com.example.ui.LingoApp
import com.example.ui.theme.LingoDeckTheme

class MainActivity : ComponentActivity() {
    private var openReviewOnStart by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        ReminderScheduler.ensureChannel(this)
        openReviewOnStart = intent?.getBooleanExtra(ReminderScheduler.EXTRA_OPEN_REVIEW, false) == true

        enableEdgeToEdge()
        setContent {
            LingoDeckTheme {
                LingoApp(openReviewOnStart = openReviewOnStart)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ReminderScheduler.EXTRA_OPEN_REVIEW, false)) {
            openReviewOnStart = true
        }
    }
}
