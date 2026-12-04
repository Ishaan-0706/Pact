package com.socialscreentime.ui.screens

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.socialscreentime.MainActivity
import com.socialscreentime.ui.theme.SocialScreentimeTheme

/**
 * Transparent restriction screen shown when the shared Instagram pool reaches 0.
 * Never disguises itself as a system error or blocks Android Settings / permission revocation.
 */
class RestrictionOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SocialScreentimeTheme {
                PoolExhaustedScreen(
                    onViewGroupPool = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                        )
                        finish()
                    }
                )
            }
        }
    }
}
