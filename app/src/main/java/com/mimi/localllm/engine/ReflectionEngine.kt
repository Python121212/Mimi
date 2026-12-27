package com.mimi.localllm.engine

import com.mimi.localllm.data.VerificationStep

data class ReflectionOutcome(
    val finalAnswer: String,
    val steps: List<VerificationStep>
)

object ReflectionEngine {

    fun buildVerifyPrompt(
        question: String,
        context: String,
        draft: String,
        criticSystemPrompt: String = "あなたは厳格な批評家・レビュアーです。回答ドラフトに含まれるエラー、事実誤認、論理的な矛盾、コードのバグ、質問への回答漏れを具体的に指摘してください。"
    ): String = buildString {
        appendLine("<|im_start|>system")
        appendLine(criticSystemPrompt)
        appendLine("最後に必ず「VERDICT: PASS」または「VERDICT: REVISE」のどちらか1行だけを出力してください。")
        appendLine("<|im_end|>")
        appendLine("<|im_start|>user")
        appendLine("【質問】")
        appendLine(question)
        if (context.isNotBlank()) {
            appendLine()
            appendLine("【参照情報】")
            appendLine(context)
        }
        appendLine()
        appendLine("【回答ドラフト】")
        appendLine(draft)
        appendLine("<|im_end|>")
        appendLine("<|im_start|>assistant")
    }

    fun buildRevisePrompt(question: String, context: String, draft: String, critique: String): String = buildString {
        appendLine("<|im_start|>system")
        appendLine("あなたは親切な日本語アシスタントです。指摘を踏まえて、改善後の最終回答のみを簡潔に出力してください。見出しやラベルは付けないでください。")
        appendLine("<|im_end|>")
        appendLine("<|im_start|>user")
        appendLine("【質問】")
        appendLine(question)
        if (context.isNotBlank()) {
            appendLine()
            appendLine("【参照情報】")
            appendLine(context)
        }
        appendLine()
        appendLine("【初回回答】")
        appendLine(draft)
        appendLine()
        appendLine("【指摘】")
        appendLine(critique)
        appendLine("<|im_end|>")
        appendLine("<|im_start|>assistant")
    }

    fun parseVerdict(rawCritique: String): String {
        val clean = ThinkingParser.stripThinking(rawCritique)
        val lines = clean.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val lastVerdictLine = lines.lastOrNull { it.contains("VERDICT", ignoreCase = true) }
            ?: return "PASS"
        return when {
            lastVerdictLine.contains("PASS", ignoreCase = true) -> "PASS"
            lastVerdictLine.contains("REVISE", ignoreCase = true) -> "REVISE"
            else -> "PASS"
        }
    }
}
