package dev.applimiter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.applimiter.ui.AppTheme
import dev.applimiter.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = LimiterStore(this)
        setContent {
            AppTheme {
                MainScreen(store)
            }
        }
    }
}
