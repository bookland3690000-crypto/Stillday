package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.TaskRepository
import com.example.ui.TodoHomeScreen
import com.example.ui.TodoViewModel
import com.example.ui.theme.StillDayTheme

// Starts directly in local-only mode; no sign-in or cloud initialization.\nclass MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StillDayTheme {
                val todoViewModel: TodoViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            TodoViewModel(
                                repository = TaskRepository(app),
                                currentUserId = TaskRepository.LOCAL_USER_ID
                            )
                        }
                    }
                )
                TodoHomeScreen(viewModel = todoViewModel)
            }
        }
    }
}
