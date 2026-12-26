package com.mimi.localllm.engine

import com.mimi.localllm.data.VerificationStep

data class ReflectionOutcome(
    val finalAnswer: String,
    val steps: List<VerificationStep>
)

object ReflectionEngine {

    fun buildVerifyPrompt(question: String, context: String, draft: String): String = buildString {
        appendLine("あなたは厳格なファクトチェッカー兼レビュアーです。")
        appendLine("以下の回答ドラフトを、質問と参照情報に照らして検証してください。")
        appendLine("必ず最後に次の形式で判定を1行だけ出力してください:")
        appendLine("VERDICT: PASS  （問題がない場合）")
        appendLine("VERDICT: REVISE（誤り・不足・論理の飛躍がある場合）")
        appendLine()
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
    }

    fun buildRevisePrompt(question: String, context: String, draft: String, critique: String): String = buildString {
        appendLine("あなたは優秀な日本語アシスタントです。")
        appendLine("検証での指摘を踏まえ、回答をより正確・明確・簡潔に書き直してください。")
        appendLine()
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
        appendLine("【検証からの指摘】")
        appendLine(critique)
        appendLine()
        appendLine("改善後の最終回答のみを出力してください。")
    }

    fun parseVerdict(rawCritique: String): String {
        val clean = ThinkingParser.stripThinking(rawCritique)
        return if (clean.contains("VERDICT: REVISE", ignoreCase = true) ||
            clean.contains("VERDICT:REVISE", ignoreCase = true)
        ) {
            "REVISE"
        } else {
            "PASS"
        }
    }
}
