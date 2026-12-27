package com.mimi.localllm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private sealed class ContentSegment {
    data class PlainText(val text: String) : ContentSegment()
    data class CodeBlock(val language: String, val code: String) : ContentSegment()
}

private val CODE_FENCE_REGEX = Regex(
    "(?:```|''')([a-zA-Z0-9_+#.-]*)\\s*\\n([\\s\\S]*?)(?:```|'''|$)"
)

private fun parseSegments(raw: String): List<ContentSegment> {
    val segments = mutableListOf<ContentSegment>()
    var lastIndex = 0

    for (match in CODE_FENCE_REGEX.findAll(raw)) {
        if (match.range.first > lastIndex) {
            val plain = raw.substring(lastIndex, match.range.first).trim('\n')
            if (plain.isNotBlank()) {
                segments.add(ContentSegment.PlainText(plain))
            }
        }
        val lang = match.groupValues[1].trim().ifBlank { "code" }
        val code = match.groupValues[2].trimEnd('\n')
        if (code.isNotBlank() || lang != "code") {
            segments.add(ContentSegment.CodeBlock(language = lang, code = code))
        }
        lastIndex = match.range.last + 1
    }

    if (lastIndex < raw.length) {
        val tail = raw.substring(lastIndex).trim('\n')
        if (tail.isNotBlank()) {
            segments.add(ContentSegment.PlainText(tail))
        }
    }

    return if (segments.isEmpty()) listOf(ContentSegment.PlainText(raw)) else segments
}

@Composable
fun MessageContent(
    text: String,
    modifier: Modifier = Modifier
) {
    val segments = remember(text) { parseSegments(text) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is ContentSegment.PlainText -> {
                    Text(
                        text = segment.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is ContentSegment.CodeBlock -> {
                    CodeBlockCard(
                        language = segment.language,
                        code = segment.code
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0F172A),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.uppercase(),
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    }
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "コードをコピー",
                        tint = if (copied) Color(0xFF2DD4BF) else Color(0xFFE2E8F0),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (copied) " コピー済み" else " コピー",
                        color = if (copied) Color(0xFF2DD4BF) else Color(0xFFE2E8F0),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Text(
                text = code,
                color = Color(0xFFE2E8F0),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}
