package com.mimi.localllm.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mimi.localllm.data.AppSettings
import com.mimi.localllm.data.ChatMessage
import com.mimi.localllm.data.ChatThread
import com.mimi.localllm.data.Citation
import com.mimi.localllm.data.DefaultModels
import com.mimi.localllm.data.ModelDownloader
import com.mimi.localllm.data.ModelSpec
import com.mimi.localllm.data.RagDatabase
import com.mimi.localllm.data.RagDocument
import com.mimi.localllm.data.Role
import com.mimi.localllm.data.SettingsStore
import com.mimi.localllm.data.VerificationStep
import com.mimi.localllm.engine.LlamaBridge
import com.mimi.localllm.engine.ReflectionEngine
import com.mimi.localllm.engine.ThinkingParser
import com.mimi.localllm.engine.WebSearchService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

data class DownloadState(
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val isDownloading: Boolean = false,
    val error: String? = null
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val ragDb = RagDatabase(application)
    private val downloader = ModelDownloader(application)
    private val webSearchService = WebSearchService()
    private val llamaBridge = LlamaBridge()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val initialThread = ChatThread(title = "新しいチャット")
    private val _threads = MutableStateFlow(listOf(initialThread))
    val threads: StateFlow<List<ChatThread>> = _threads.asStateFlow()

    private val _activeThreadId = MutableStateFlow(initialThread.id)
    val activeThreadId: StateFlow<String> = _activeThreadId.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _documents = MutableStateFlow<List<RagDocument>>(ragDb.listDocuments())
    val documents: StateFlow<List<RagDocument>> = _documents.asStateFlow()

    private val _modelPaths = MutableStateFlow<Map<String, String>>(emptyMap())
    val modelPaths: StateFlow<Map<String, String>> = _modelPaths.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    private val _pendingImageUri = MutableStateFlow<Uri?>(null)
    val pendingImageUri: StateFlow<Uri?> = _pendingImageUri.asStateFlow()

    private val _activeModelLabel = MutableStateFlow("未読み込み")
    val activeModelLabel: StateFlow<String> = _activeModelLabel.asStateFlow()

    private var generationJob: Job? = null
    private val downloadCancelled = mutableMapOf<String, Boolean>()

    init {
        refreshModelPaths()
    }

    fun isNativeEngineLinked(): Boolean = llamaBridge.isNativeLinked()

    fun refreshModelPaths() {
        val map = mutableMapOf<String, String>()
        for (spec in DefaultModels.ALL) {
            downloader.resolvePath(spec, settingsStore)?.let { map[spec.id] = it }
        }
        _modelPaths.value = map
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        settingsStore.save(updated)
    }

    fun setPendingImage(uri: Uri?) {
        _pendingImageUri.value = uri
    }

    fun createNewChat() {
        syncActiveThread()
        stopGeneration()
        val newThread = ChatThread(title = "新しいチャット")
        _threads.update { listOf(newThread) + it }
        _activeThreadId.value = newThread.id
        _messages.value = emptyList()
    }

    fun selectThread(threadId: String) {
        if (threadId == _activeThreadId.value) return
        syncActiveThread()
        stopGeneration()
        val target = _threads.value.find { it.id == threadId } ?: return
        _activeThreadId.value = target.id
        _messages.value = target.messages
    }

    fun deleteThread(threadId: String) {
        val remaining = _threads.value.filterNot { it.id == threadId }
        if (remaining.isEmpty()) {
            val fresh = ChatThread(title = "新しいチャット")
            _threads.value = listOf(fresh)
            _activeThreadId.value = fresh.id
            _messages.value = emptyList()
        } else {
            _threads.value = remaining
            if (_activeThreadId.value == threadId) {
                val next = remaining.first()
                _activeThreadId.value = next.id
                _messages.value = next.messages
            }
        }
    }

    private fun syncActiveThread() {
        val id = _activeThreadId.value
        val msgs = _messages.value
        val firstUser = msgs.firstOrNull { it.role == Role.USER }?.content?.take(20)
        _threads.update { list ->
            list.map { t ->
                if (t.id == id) {
                    t.copy(
                        title = firstUser ?: t.title,
                        messages = msgs,
                        updatedAt = System.currentTimeMillis()
                    )
                } else t
            }
        }
    }

    fun clearChat() {
        stopGeneration()
        _messages.value = emptyList()
        syncActiveThread()
    }

    fun stopGeneration() {
        llamaBridge.requestStop()
        generationJob?.cancel()
        generationJob = null
        _isGenerating.value = false
    }

    fun sendMessage(userInput: String) {
        val text = userInput.trim()
        val imageUri = _pendingImageUri.value
        if (text.isEmpty() && imageUri == null) return
        if (_isGenerating.value) return

        val promptText = text.ifEmpty { "この画像の内容を詳しく説明してください。" }
        _pendingImageUri.value = null

        val userMsg = ChatMessage(
            role = Role.USER,
            content = promptText,
            attachedImageUri = imageUri?.toString()
        )
        val assistantMsg = ChatMessage(
            role = Role.ASSISTANT,
            content = "",
            statusText = "準備中...",
            isStreaming = true
        )
        _messages.update { it + userMsg + assistantMsg }
        _isGenerating.value = true

        generationJob = viewModelScope.launch(Dispatchers.IO) {
            val s = _settings.value
            val citations = mutableListOf<Citation>()
            val contextParts = mutableListOf<String>()
            var visionSummary = ""

            try {
                // 1) Vision analysis via Qwen3.5-2B + mmproj-F16.gguf (model swap)
                if (imageUri != null) {
                    updateAssistant(assistantMsg.id) {
                        it.copy(statusText = "画像を解析中 (Qwen3.5-2B + mmproj-F16)...")
                    }
                    visionSummary = runVisionPass(s)
                    updateAssistant(assistantMsg.id) {
                        it.copy(visionAnalysis = visionSummary)
                    }
                    if (visionSummary.isNotBlank()) {
                        contextParts.add("【画像解析結果 (Qwen3.5-2B)】\n$visionSummary")
                    }
                }

                val isGreeting = isSimpleGreeting(promptText)

                // 2) Web Search (skip for simple greetings)
                if (s.webSearchEnabled && !isGreeting) {
                    updateAssistant(assistantMsg.id) { it.copy(statusText = "Web検索中...") }
                    val webResults = webSearchService.search(promptText, s.webSearchMaxResults)
                    if (webResults.isNotEmpty()) {
                        webResults.forEach { res ->
                            citations.add(res.toCitation())
                            contextParts.add("【Web: ${res.title}】\nURL: ${res.url}\n${res.pageExcerpt}")
                        }
                    }
                    updateAssistant(assistantMsg.id) { it.copy(citations = citations.toList()) }
                }

                // 3) Local RAG
                if (s.ragEnabled) {
                    val ragChunks = ragDb.search(promptText, s.ragTopK)
                    if (ragChunks.isNotEmpty()) {
                        ragChunks.forEach { chunk ->
                            citations.add(
                                Citation(
                                    title = chunk.title,
                                    source = chunk.sourceName,
                                    isWeb = false,
                                    snippet = chunk.content.take(120)
                                )
                            )
                            contextParts.add("【ローカル資料: ${chunk.title} (${chunk.sourceName})】\n${chunk.content}")
                        }
                        updateAssistant(assistantMsg.id) { it.copy(citations = citations.toList()) }
                    }
                }

                // 4) Load main model
                val selectedMainSpec = DefaultModels.ALL.find { it.id == s.preferredMainModelId }
                    ?: DefaultModels.MAIN_4B
                updateAssistant(assistantMsg.id) {
                    it.copy(statusText = "メインモデルで生成中 (${selectedMainSpec.name})...")
                }
                ensureMainModelLoaded(s)

                val fullContext = contextParts.joinToString("\n\n")
                val draftPrompt = buildMainPrompt(s, promptText, fullContext)

                val rawDraft = StringBuilder()
                llamaBridge.generate(
                    prompt = draftPrompt,
                    maxTokens = s.maxTokens,
                    temperature = s.temperature
                ) { token ->
                    rawDraft.append(token)
                    val rawStr = rawDraft.toString()
                    if (hasRepetitionLoop(rawStr)) {
                        llamaBridge.requestStop()
                    }
                    val parsed = ThinkingParser.parse(rawStr)
                    updateAssistant(assistantMsg.id) {
                        it.copy(
                            thinking = if (s.thinkingEnabled) parsed.thinking else "",
                            content = parsed.answer,
                            statusText = if (parsed.isInsideThink) "思考中..." else "回答を生成中..."
                        )
                    }
                }

                val parsedDraft = ThinkingParser.parse(rawDraft.toString())
                var currentAnswer = trimTrailingRepetition(
                    parsedDraft.answer.ifBlank { rawDraft.toString().trim() }
                )
                var combinedThinking = if (s.thinkingEnabled) parsedDraft.thinking else ""
                val verificationSteps = mutableListOf<VerificationStep>()

                // 5) Optional Self-Reflection / Verification Loop (skip for simple greetings)
                if (s.reflectionEnabled && s.reflectionMaxIterations > 0 && !isGreeting) {
                    for (iter in 1..s.reflectionMaxIterations) {
                        updateAssistant(assistantMsg.id) {
                            it.copy(statusText = "自己検証中 (#$iter/${s.reflectionMaxIterations})...")
                        }
                        val verifyPrompt = ReflectionEngine.buildVerifyPrompt(
                            question = promptText,
                            context = fullContext,
                            draft = currentAnswer,
                            criticSystemPrompt = s.criticPrompt
                        )
                        val critiqueBuf = StringBuilder()
                        llamaBridge.generate(
                            prompt = verifyPrompt,
                            maxTokens = (s.maxTokens / 2).coerceAtLeast(256),
                            temperature = 0.2f
                        ) { token -> critiqueBuf.append(token) }

                        val critiqueClean = ThinkingParser.stripThinking(critiqueBuf.toString())
                        val verdict = ReflectionEngine.parseVerdict(critiqueClean)
                        val shouldRevise = verdict == "REVISE"

                        verificationSteps.add(
                            VerificationStep(
                                iteration = iter,
                                verdict = verdict,
                                critique = critiqueClean.take(400),
                                revised = shouldRevise
                            )
                        )
                        updateAssistant(assistantMsg.id) {
                            it.copy(verificationSteps = verificationSteps.toList())
                        }

                        if (!shouldRevise) break

                        updateAssistant(assistantMsg.id) {
                            it.copy(statusText = "検証結果をもとに回答を修正中 (#$iter)...")
                        }
                        val revisePrompt = ReflectionEngine.buildRevisePrompt(
                            question = promptText,
                            context = fullContext,
                            draft = currentAnswer,
                            critique = critiqueClean
                        )
                        val revisedBuf = StringBuilder()
                        llamaBridge.generate(
                            prompt = revisePrompt,
                            maxTokens = s.maxTokens,
                            temperature = s.temperature
                        ) { token ->
                            revisedBuf.append(token)
                            val parsedRev = ThinkingParser.parse(revisedBuf.toString())
                            updateAssistant(assistantMsg.id) {
                                it.copy(content = parsedRev.answer)
                            }
                        }
                        val parsedRev = ThinkingParser.parse(revisedBuf.toString())
                        currentAnswer = parsedRev.answer.ifBlank { revisedBuf.toString().trim() }
                    }
                }

                updateAssistant(assistantMsg.id) {
                    it.copy(
                        content = currentAnswer,
                        thinking = combinedThinking,
                        visionAnalysis = visionSummary,
                        verificationSteps = verificationSteps,
                        citations = citations,
                        statusText = null,
                        isStreaming = false
                    )
                }
            } catch (e: Exception) {
                updateAssistant(assistantMsg.id) {
                    it.copy(
                        content = if (it.content.isBlank()) "エラーが発生しました: ${e.message}" else it.content,
                        statusText = null,
                        isStreaming = false
                    )
                }
            } finally {
                _isGenerating.value = false
            }
        }
    }

    private fun runVisionPass(s: AppSettings): String {
        val visionSpec = if (s.preferredVisionModelId == DefaultModels.VISION_2B_Q80.id) {
            DefaultModels.VISION_2B_Q80
        } else {
            DefaultModels.VISION_2B_Q6K
        }
        val visionPath = _modelPaths.value[visionSpec.id]
        val mmprojPath = _modelPaths.value[DefaultModels.MMPROJ_F16.id]

        if (visionPath == null || mmprojPath == null) {
            return "画像認識モデル（${visionSpec.name}）または mmproj-F16.gguf が未ダウンロードです。モデルタブから準備すると画像解析が有効になります。"
        }

        // Swap: unload 4B -> load 2B + mmproj -> analyze -> unload 2B
        llamaBridge.unloadModel()
        _activeModelLabel.value = "${visionSpec.name} + mmproj-F16"
        val loaded = llamaBridge.loadModel(
            modelPath = visionPath,
            mmprojPath = mmprojPath,
            nCtx = s.contextLength,
            nThreads = s.threads
        )
        if (!loaded) {
            llamaBridge.unloadModel()
            return "画像認識モデルの読み込みに失敗しました。"
        }

        val out = StringBuilder()
        llamaBridge.generate(
            prompt = "添付された画像の内容・文字(OCR)・レイアウトを日本語で詳しく構造化して説明してください。",
            maxTokens = 512,
            temperature = 0.2f
        ) { out.append(it) }

        llamaBridge.unloadModel()
        _activeModelLabel.value = "切り替え中..."
        return ThinkingParser.stripThinking(out.toString())
    }

    private fun ensureMainModelLoaded(s: AppSettings) {
        val mainSpec = DefaultModels.ALL.find { it.id == s.preferredMainModelId }
            ?: DefaultModels.MAIN_4B
        val mainPath = _modelPaths.value[mainSpec.id] ?: return
        if (llamaBridge.loadedModelPath == mainPath) return
        llamaBridge.unloadModel()
        val ok = llamaBridge.loadModel(
            modelPath = mainPath,
            mmprojPath = null,
            nCtx = s.contextLength,
            nThreads = s.threads
        )
        _activeModelLabel.value = if (ok) mainSpec.name else "読み込み失敗"
    }

    private fun buildMainPrompt(s: AppSettings, userQuestion: String, context: String): String = buildString {
        appendLine("<|im_start|>system")
        appendLine(s.systemPrompt)
        if (!s.thinkingEnabled) {
            appendLine("思考タグ(<think>)は使わず、直接回答のみを出力してください。")
        }
        appendLine("<|im_end|>")
        appendLine("<|im_start|>user")
        if (context.isNotBlank()) {
            appendLine("以下の参照情報をもとに、質問に対して日本語で分かりやすく要約して回答してください。参照情報の事実を優先し、存在しない詳細を勝手に作らないでください。")
            appendLine()
            appendLine(context)
            appendLine()
        }
        appendLine(userQuestion)
        appendLine("<|im_end|>")
        appendLine("<|im_start|>assistant")
    }

    private fun isSimpleGreeting(text: String): Boolean {
        val norm = text.trim().lowercase().trimEnd('!', '！', '。', '?', '？', ' ')
        if (norm.length > 12) return false
        val greetings = setOf(
            "こんにちは", "おはよう", "おはようございます", "こんばんは",
            "ありがとう", "ありがとうございます", "やあ", "はじめまして",
            "hello", "hi", "hey", "thanks", "thank you"
        )
        return norm in greetings
    }

    private fun hasRepetitionLoop(text: String): Boolean {
        val n = text.length
        if (n < 24) return false
        for (len in 4..40) {
            if (n < len * 4) break
            val tail = text.substring(n - len, n)
            if (text.substring(n - len * 2, n - len) == tail &&
                text.substring(n - len * 3, n - len * 2) == tail &&
                text.substring(n - len * 4, n - len * 3) == tail
            ) {
                return true
            }
        }
        return false
    }

    private fun trimTrailingRepetition(text: String): String {
        var result = text
        for (len in 4..40) {
            while (result.length >= len * 2) {
                val n = result.length
                val tail = result.substring(n - len, n)
                if (result.substring(n - len * 2, n - len) == tail) {
                    result = result.substring(0, n - len)
                } else {
                    break
                }
            }
        }
        return result.trim()
    }

    private fun updateAssistant(id: String, transform: (ChatMessage) -> ChatMessage) {
        _messages.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    // Model download & local file import
    fun startDownload(spec: ModelSpec) {
        if (_downloads.value[spec.id]?.isDownloading == true) return
        downloadCancelled[spec.id] = false
        _downloads.update { it + (spec.id to DownloadState(isDownloading = true)) }

        viewModelScope.launch {
            val result = downloader.download(
                spec = spec,
                onProgress = { dl, total ->
                    val frac = if (total > 0L) dl.toFloat() / total.toFloat() else 0f
                    _downloads.update {
                        it + (spec.id to DownloadState(
                            progress = frac,
                            downloadedBytes = dl,
                            totalBytes = total,
                            isDownloading = true
                        ))
                    }
                },
                isCancelled = { downloadCancelled[spec.id] == true }
            )
            result.onSuccess {
                _downloads.update { map -> map - spec.id }
                refreshModelPaths()
                when (spec.role) {
                    com.mimi.localllm.data.ModelRole.MAIN_LLM ->
                        updateSettings { s -> s.copy(preferredMainModelId = spec.id) }
                    com.mimi.localllm.data.ModelRole.VISION_LLM ->
                        updateSettings { s -> s.copy(preferredVisionModelId = spec.id) }
                    else -> {}
                }
            }.onFailure { err ->
                _downloads.update {
                    it + (spec.id to DownloadState(isDownloading = false, error = err.message))
                }
            }
        }
    }

    fun cancelDownload(spec: ModelSpec) {
        downloadCancelled[spec.id] = true
    }

    fun deleteModel(spec: ModelSpec) {
        downloader.delete(spec, settingsStore)
        refreshModelPaths()
    }

    fun importLocalModel(spec: ModelSpec, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val target = File(downloader.modelsDir(), spec.fileName)
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                settingsStore.setCustomModelPath(spec.id, target.absolutePath)
                refreshModelPaths()
            } catch (_: Exception) {
            }
        }
    }

    // RAG Document management
    fun addRagDocument(title: String, sourceName: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            ragDb.addDocument(title, sourceName, content)
            _documents.value = ragDb.listDocuments()
        }
    }

    fun importRagTextFile(uri: Uri, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (text.isNotBlank()) {
                    ragDb.addDocument(displayName, displayName, text)
                    _documents.value = ragDb.listDocuments()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun deleteRagDocument(docId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            ragDb.deleteDocument(docId)
            _documents.value = ragDb.listDocuments()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopGeneration()
        llamaBridge.unloadModel()
    }
}
