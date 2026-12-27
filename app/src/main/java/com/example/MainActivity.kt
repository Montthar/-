package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.data.configureAppCheck
import com.example.ui.MalzamatiRoot
import com.example.ui.theme.MalzamatiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Required before any Compose UI, ViewModel, or Firebase AI Logic call.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MalzamatiTheme {
                MalzamatiRoot()
            }
        }
    }
}
