package com.mimi.localllm.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mimi.localllm.data.DefaultModels
import com.mimi.localllm.data.ModelRole
import com.mimi.localllm.data.ModelSpec
import com.mimi.localllm.ui.ChatViewModel
import com.mimi.localllm.ui.DownloadState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(viewModel: ChatViewModel) {
    val modelPaths by viewModel.modelPaths.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val settings by viewModel.settings.collectAsState()

    var pendingImportSpec by remember { mutableStateOf<ModelSpec?>(null) }
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val spec = pendingImportSpec
        if (uri != null && spec != null) {
            viewModel.importLocalModel(spec, uri)
        }
        pendingImportSpec = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text("モデル管理", fontWeight = FontWeight.Bold)
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "2モデル構成（自動切り替え）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "画像添付時は Qwen3.5-2B + mmproj-F16.gguf を読み込んで解析し、終了後に Qwen3.5-4B (Q4_K_M) へ自動切り替えして回答します。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            items(DefaultModels.ALL, key = { it.id }) { spec ->
                val isInstalled = modelPaths.containsKey(spec.id)
                val dlState = downloads[spec.id]
                val isMainChoice = spec.role == ModelRole.MAIN_LLM
                val isPreferredMain = settings.preferredMainModelId == spec.id
                val isVisionChoice = spec.role == ModelRole.VISION_LLM
                val isPreferredVision = settings.preferredVisionModelId == spec.id

                ModelCard(
                    spec = spec,
                    isInstalled = isInstalled,
                    downloadState = dlState,
                    isSelectable = isMainChoice || isVisionChoice,
                    isSelected = (isMainChoice && isPreferredMain) || (isVisionChoice && isPreferredVision),
                    selectedLabel = if (isMainChoice) "メイン会話に使用するモデル（選択中）" else "画像解析に使用するモデル（選択中）",
                    unselectedLabel = if (isMainChoice) "このモデルをメイン会話に使用" else "この量子化を画像解析に使用",
                    onSelect = {
                        if (isMainChoice) {
                            viewModel.updateSettings { it.copy(preferredMainModelId = spec.id) }
                        } else if (isVisionChoice) {
                            viewModel.updateSettings { it.copy(preferredVisionModelId = spec.id) }
                        }
                    },
                    onDownload = { viewModel.startDownload(spec) },
                    onCancel = { viewModel.cancelDownload(spec) },
                    onImport = {
                        pendingImportSpec = spec
                        filePicker.launch(arrayOf("*/*"))
                    },
                    onDelete = { viewModel.deleteModel(spec) }
                )
            }
        }
    }
}

@Composable
private fun ModelCard(
    spec: ModelSpec,
    isInstalled: Boolean,
    downloadState: DownloadState?,
    isSelectable: Boolean,
    isSelected: Boolean,
    selectedLabel: String,
    unselectedLabel: String,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.role.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isInstalled) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "準備完了",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "${spec.approxSizeLabel}・${spec.description}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isSelectable) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    RadioButton(selected = isSelected, onClick = onSelect)
                    Text(
                        text = if (isSelected) selectedLabel else unselectedLabel,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (downloadState?.isDownloading == true) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { downloadState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pct = (downloadState.progress * 100).toInt()
                    Text(
                        text = "ダウンロード中... $pct%",
                        style = MaterialTheme.typography.labelSmall
                    )
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "キャンセル")
                    }
                }
            } else {
                if (downloadState?.error != null) {
                    Text(
                        text = "エラー: ${downloadState.error}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isInstalled) {
                        Button(onClick = onDownload, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Text(" ダウンロード")
                        }
                        OutlinedButton(onClick = onImport) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                            Text(" 選択")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null)
                            Text(" 削除")
                        }
                    }
                }
            }
        }
    }
}
