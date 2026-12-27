package com.mimi.localllm.data

import java.util.UUID

enum class Role {
    USER,
    ASSISTANT
}

enum class ModelRole(val label: String) {
    MAIN_LLM("メインLLM (会話・RAG・自己検証)"),
    VISION_LLM("画像認識LLM (Qwen3.5-2B)"),
    VISION_PROJECTOR("視覚プロジェクタ (mmproj-F16)")
}

data class ModelSpec(
    val id: String,
    val name: String,
    val role: ModelRole,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeLabel: String,
    val description: String
)

object DefaultModels {
    val MAIN_LIGHT_05B = ModelSpec(
        id = "qwen25-05b-q4km",
        name = "Qwen2.5-0.5B-Instruct (超軽量・Q4_K_M)",
        role = ModelRole.MAIN_LLM,
        fileName = "Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/bartowski/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
        approxSizeLabel = "約 0.4 GB",
        description = "超軽量・高速動作。低メモリ端末やテスト・簡単な会話向け。"
    )

    val MAIN_LIGHT_15B = ModelSpec(
        id = "qwen25-15b-q4km",
        name = "Qwen2.5-1.5B-Instruct (軽量・Q4_K_M)",
        role = ModelRole.MAIN_LLM,
        fileName = "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/bartowski/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
        approxSizeLabel = "約 1.0 GB",
        description = "軽量と日本語精度のバランス型。日常使いにおすすめ。"
    )

    val MAIN_4B = ModelSpec(
        id = "qwen35-4b-q4km",
        name = "Qwen3.5-4B (Q4_K_M)",
        role = ModelRole.MAIN_LLM,
        fileName = "Qwen_Qwen3.5-4B-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/bartowski/Qwen_Qwen3.5-4B-GGUF/resolve/main/Qwen_Qwen3.5-4B-Q4_K_M.gguf",
        approxSizeLabel = "約 2.7 GB",
        description = "メイン推論・会話・Web/RAG回答・自己検証を担当します。"
    )

    val VISION_2B_Q6K = ModelSpec(
        id = "qwen35-2b-q6k",
        name = "Qwen3.5-2B (Q6_K)",
        role = ModelRole.VISION_LLM,
        fileName = "Qwen_Qwen3.5-2B-Q6_K.gguf",
        downloadUrl = "https://huggingface.co/bartowski/Qwen_Qwen3.5-2B-GGUF/resolve/main/Qwen_Qwen3.5-2B-Q6_K.gguf",
        approxSizeLabel = "約 1.7 GB",
        description = "画像読み込み専用（バランス重視）。メモリ余裕が少ない端末向け。"
    )

    val VISION_2B_Q80 = ModelSpec(
        id = "qwen35-2b-q80",
        name = "Qwen3.5-2B (Q8_0)",
        role = ModelRole.VISION_LLM,
        fileName = "Qwen_Qwen3.5-2B-Q8_0.gguf",
        downloadUrl = "https://huggingface.co/bartowski/Qwen_Qwen3.5-2B-GGUF/resolve/main/Qwen_Qwen3.5-2B-Q8_0.gguf",
        approxSizeLabel = "約 2.1 GB",
        description = "画像読み込み専用（高精度・OCR重視）。"
    )

    val MMPROJ_F16 = ModelSpec(
        id = "qwen35-2b-mmproj-f16",
        name = "mmproj-F16.gguf (Qwen3.5-2B用)",
        role = ModelRole.VISION_PROJECTOR,
        fileName = "mmproj-Qwen_Qwen3.5-2B-f16.gguf",
        downloadUrl = "https://huggingface.co/bartowski/Qwen_Qwen3.5-2B-GGUF/resolve/main/mmproj-Qwen_Qwen3.5-2B-f16.gguf",
        approxSizeLabel = "約 0.8 GB",
        description = "画像エンコーダ（Visionモデルと組み合わせて使用）。"
    )

    val ALL = listOf(MAIN_LIGHT_05B, MAIN_LIGHT_15B, MAIN_4B, VISION_2B_Q6K, VISION_2B_Q80, MMPROJ_F16)
}

data class Citation(
    val title: String,
    val source: String,
    val isWeb: Boolean,
    val snippet: String = ""
)

data class VerificationStep(
    val iteration: Int,
    val verdict: String,
    val critique: String,
    val revised: Boolean
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val content: String,
    val thinking: String = "",
    val visionAnalysis: String = "",
    val verificationSteps: List<VerificationStep> = emptyList(),
    val citations: List<Citation> = emptyList(),
    val attachedImageUri: String? = null,
    val statusText: String? = null,
    val isStreaming: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class RagDocument(
    val id: Long,
    val title: String,
    val sourceName: String,
    val chunkCount: Int,
    val createdAt: Long
)

data class RagChunk(
    val id: Long,
    val docId: Long,
    val title: String,
    val sourceName: String,
    val content: String,
    val score: Double = 0.0
)

data class ChatThread(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "新しいチャット",
    val messages: List<ChatMessage> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class AppSettings(
    val systemPrompt: String = "あなたは優秀で親切な日本語アシスタント「Mimi」です。正確で分かりやすく回答してください。",
    val criticPrompt: String = "あなたは厳格な批評家・レビュアーです。回答ドラフトに含まれるエラー、事実誤認、論理的な矛盾、コードのバグ、質問への回答漏れを具体的に指摘してください。",
    val temperature: Float = 0.7f,
    val contextLength: Int = 4096,
    val maxTokens: Int = 1024,
    val threads: Int = 4,
    val thinkingEnabled: Boolean = true,
    val autoCollapseThinking: Boolean = true,
    val webSearchEnabled: Boolean = false,
    val webSearchMaxResults: Int = 3,
    val ragEnabled: Boolean = true,
    val ragTopK: Int = 3,
    val reflectionEnabled: Boolean = false,
    val reflectionMaxIterations: Int = 1,
    val preferredMainModelId: String = DefaultModels.MAIN_4B.id,
    val preferredVisionModelId: String = DefaultModels.VISION_2B_Q6K.id
)
