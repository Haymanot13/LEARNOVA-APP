package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.ai.ModelManager
import com.example.data.auth.AuthRepository
import com.example.data.repository.LearnovaRepository
import com.example.ui.LearnovaApp
import com.example.ui.theme.LearnovaTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = LearnovaRepository(applicationContext)
        val authRepository = AuthRepository(applicationContext)
        val modelManager = ModelManager()

        setContent {
            LearnovaTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LearnovaApp(
                        repository = repository,
                        authRepository = authRepository,
                        modelManager = modelManager
                    )
                }
            }
        }
    }
}
