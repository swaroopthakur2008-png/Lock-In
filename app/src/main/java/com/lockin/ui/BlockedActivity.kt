package com.lockin.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.lockin.data.FocusRepository

class BlockedActivity : ComponentActivity() {
    private val expiryHandler = Handler(Looper.getMainLooper())
    private val expiryCheck = object : Runnable {
        override fun run() {
            if (FocusRepository(this@BlockedActivity).activeEndTime() <= System.currentTimeMillis()) {
                finish()
            } else {
                expiryHandler.postDelayed(this, 1_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reason = intent.getStringExtra(EXTRA_REASON) ?: "This content is on your focus blocklist."
        val repository = FocusRepository(this)
        setContent {
            LockInTheme {
                BlockedScreen(
                    reason = reason,
                    strict = repository.settings().strictMode,
                    onReturn = { finish() },
                    onEnd = {
                        repository.finishSession()
                        finish()
                    }

                    override fun onResume() {
                        super.onResume()
                        expiryHandler.post(expiryCheck)
                    }

                    override fun onPause() {
                        expiryHandler.removeCallbacks(expiryCheck)
                        super.onPause()
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_REASON = "block_reason"
    }
}
