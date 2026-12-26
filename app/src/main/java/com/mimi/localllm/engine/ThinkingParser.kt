package com.mimi.localllm.engine

data class ParsedStream(
    val thinking: String,
    val answer: String,
    val isInsideThink: Boolean
)

/**
 * Splits streaming LLM output containing `<think>...</think>` into separate
 * thinking and final answer streams in real time.
 */
object ThinkingParser {
    private const val OPEN_TAG = "<think>"
    private const val CLOSE_TAG = "</think>"

    fun parse(raw: String): ParsedStream {
        val thinkingBuilder = StringBuilder()
        val answerBuilder = StringBuilder()
        var idx = 0
        var inThink = false

        while (idx < raw.length) {
            if (!inThink) {
                val openPos = raw.indexOf(OPEN_TAG, idx)
                if (openPos < 0) {
                    answerBuilder.append(raw.substring(idx))
                    break
                }
                answerBuilder.append(raw.substring(idx, openPos))
                idx = openPos + OPEN_TAG.length
                inThink = true
            } else {
                val closePos = raw.indexOf(CLOSE_TAG, idx)
                if (closePos < 0) {
                    thinkingBuilder.append(raw.substring(idx))
                    break
                }
                thinkingBuilder.append(raw.substring(idx, closePos))
                idx = closePos + CLOSE_TAG.length
                inThink = false
            }
        }

        return ParsedStream(
            thinking = thinkingBuilder.toString().trim(),
            answer = answerBuilder.toString().trimStart(),
            isInsideThink = inThink
        )
    }

    fun stripThinking(raw: String): String = parse(raw).answer.trim()
}
