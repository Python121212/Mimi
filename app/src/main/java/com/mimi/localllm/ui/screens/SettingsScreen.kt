package com.mimi.localllm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mimi.localllm.ui.ChatViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: ChatViewModel) {
    val settings by viewModel.settings.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("設定", fontWeight = FontWeight.Bold) }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("システムプロンプト", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = settings.systemPrompt,
                            onValueChange = { value ->
                                viewModel.updateSettings { it.copy(systemPrompt = value) }
                            },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Thinking（思考プロセス）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SwitchRow(
                            label = "Thinking 表示を有効にする",
                            checked = settings.thinkingEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(thinkingEnabled = v) } }
                        )
                        SwitchRow(
                            label = "回答完了後に自動で折りたたむ",
                            checked = settings.autoCollapseThinking,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoCollapseThinking = v) } }
                        )
                    }
                }
            }

            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("自己反省・検証ループ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SwitchRow(
                            label = "自己検証を有効にする",
                            checked = settings.reflectionEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(reflectionEnabled = v) } }
                        )
                        Text(
                            text = "批評家プロンプト（エラー・矛盾チェック用）",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = settings.criticPrompt,
                            onValueChange = { value ->
                                viewModel.updateSettings { it.copy(criticPrompt = value) }
                            },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "最大検証回数: ${settings.reflectionMaxIterations} 回",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = settings.reflectionMaxIterations.toFloat(),
                            onValueChange = { v ->
                                viewModel.updateSettings { it.copy(reflectionMaxIterations = v.roundToInt().coerceIn(1, 3)) }
                            },
                            valueRange = 1f..3f,
                            steps = 1
                        )
                    }
                }
            }

            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("推論パラメータ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Temperature: ${"%.2f".format(settings.temperature)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = settings.temperature,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(temperature = v) } },
                            valueRange = 0.0f..1.5f
                        )
                        Text(
                            text = "コンテキスト長: ${settings.contextLength}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = settings.contextLength.toFloat(),
                            onValueChange = { v ->
                                val rounded = ((v / 512f).roundToInt() * 512).coerceIn(1024, 8192)
                                viewModel.updateSettings { it.copy(contextLength = rounded) }
                            },
                            valueRange = 1024f..8192f
                        )
                        Text(
                            text = "Web検索の取得件数: ${settings.webSearchMaxResults} 件",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = settings.webSearchMaxResults.toFloat(),
                            onValueChange = { v ->
                                viewModel.updateSettings { it.copy(webSearchMaxResults = v.roundToInt().coerceIn(1, 5)) }
                            },
                            valueRange = 1f..5f,
                            steps = 3
                        )
                    }
                }
            }

            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("エンジン状態", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (viewModel.isNativeEngineLinked()) {
                                "llama.cpp ネイティブエンジン有効 (arm64-v8a)"
                            } else {
                                "スタブモード（GitHub Actions ビルドで llama.cpp をリンク）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
