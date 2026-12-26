package com.mimi.localllm.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.mimi.localllm.ui.screens.ChatScreen
import com.mimi.localllm.ui.screens.KnowledgeScreen
import com.mimi.localllm.ui.screens.ModelsScreen
import com.mimi.localllm.ui.screens.SettingsScreen

enum class MimiTab(val label: String, val icon: ImageVector) {
    CHAT("チャット", Icons.Rounded.ChatBubbleOutline),
    MODELS("モデル", Icons.Rounded.Memory),
    KNOWLEDGE("ナレッジ", Icons.Rounded.Description),
    SETTINGS("設定", Icons.Rounded.Settings)
}

@Composable
fun MainScreen(viewModel: ChatViewModel) {
    var currentTab by rememberSaveable { mutableStateOf(MimiTab.CHAT) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                MimiTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                MimiTab.CHAT -> ChatScreen(viewModel)
                MimiTab.MODELS -> ModelsScreen(viewModel)
                MimiTab.KNOWLEDGE -> KnowledgeScreen(viewModel)
                MimiTab.SETTINGS -> SettingsScreen(viewModel)
            }
        }
    }
}
