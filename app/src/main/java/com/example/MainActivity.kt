package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.ai.IaioAiRepository
import com.example.data.local.AppDatabase
import com.example.data.preferences.StudentPreferencesRepository
import com.example.data.repository.ChatRepository
import com.example.ui.components.IaioChatScreen
import com.example.ui.theme.IaioAiTheme
import com.example.ui.viewmodel.ChatViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val aiRepository = IaioAiRepository(applicationContext)
        val chatRepository = ChatRepository(database.chatDao(), aiRepository)
        val preferencesRepository = StudentPreferencesRepository(applicationContext)

        val viewModel = ViewModelProvider(
            this,
            ChatViewModel.Factory(chatRepository, preferencesRepository)
        )[ChatViewModel::class.java]

        setContent {
            IaioAiTheme {
                IaioChatScreen(viewModel = viewModel)
            }
        }
    }
}
