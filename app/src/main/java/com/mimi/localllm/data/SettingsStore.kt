package com.mimi.localllm.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("mimi_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        systemPrompt = prefs.getString("system_prompt", AppSettings().systemPrompt) ?: AppSettings().systemPrompt,
        criticPrompt = prefs.getString("critic_prompt", AppSettings().criticPrompt) ?: AppSettings().criticPrompt,
        temperature = prefs.getFloat("temperature", 0.7f),
        contextLength = prefs.getInt("context_length", 4096),
        maxTokens = prefs.getInt("max_tokens", 1024),
        threads = prefs.getInt("threads", 4),
        thinkingEnabled = prefs.getBoolean("thinking_enabled", true),
        autoCollapseThinking = prefs.getBoolean("auto_collapse_thinking", true),
        webSearchEnabled = prefs.getBoolean("web_search_enabled", false),
        webSearchMaxResults = prefs.getInt("web_search_max_results", 3),
        ragEnabled = prefs.getBoolean("rag_enabled", true),
        ragTopK = prefs.getInt("rag_top_k", 3),
        reflectionEnabled = prefs.getBoolean("reflection_enabled", false),
        reflectionMaxIterations = prefs.getInt("reflection_max_iterations", 1),
        preferredMainModelId = prefs.getString("preferred_main_model_id", DefaultModels.MAIN_4B.id)
            ?: DefaultModels.MAIN_4B.id,
        preferredVisionModelId = prefs.getString("preferred_vision_model_id", DefaultModels.VISION_2B_Q6K.id)
            ?: DefaultModels.VISION_2B_Q6K.id
    )

    fun save(s: AppSettings) {
        prefs.edit()
            .putString("system_prompt", s.systemPrompt)
            .putFloat("temperature", s.temperature)
            .putInt("context_length", s.contextLength)
            .putInt("max_tokens", s.maxTokens)
            .putInt("threads", s.threads)
            .putBoolean("thinking_enabled", s.thinkingEnabled)
            .putBoolean("auto_collapse_thinking", s.autoCollapseThinking)
            .putBoolean("web_search_enabled", s.webSearchEnabled)
            .putInt("web_search_max_results", s.webSearchMaxResults)
            .putBoolean("rag_enabled", s.ragEnabled)
            .putInt("rag_top_k", s.ragTopK)
            .putBoolean("reflection_enabled", s.reflectionEnabled)
            .putInt("reflection_max_iterations", s.reflectionMaxIterations)
            .putString("preferred_main_model_id", s.preferredMainModelId)
            .putString("preferred_vision_model_id", s.preferredVisionModelId)
            .apply()
    }

    fun getCustomModelPath(modelId: String): String? =
        prefs.getString("model_path_$modelId", null)

    fun setCustomModelPath(modelId: String, path: String?) {
        prefs.edit().apply {
            if (path == null) remove("model_path_$modelId")
            else putString("model_path_$modelId", path)
        }.apply()
    }
}
