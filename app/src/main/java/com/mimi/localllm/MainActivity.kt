package com.mimi.localllm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mimi.localllm.ui.ChatViewModel
import com.mimi.localllm.ui.MainScreen
import com.mimi.localllm.ui.theme.MimiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MimiTheme {
                val vm: ChatViewModel = viewModel()
                MainScreen(vm)
            }
        }
    }
}
