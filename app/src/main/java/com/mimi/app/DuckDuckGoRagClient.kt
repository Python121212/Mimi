package com.mimi.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RagResult(
    val title: String,
    val snippet: String,
    val url: String,
)

/**
 * Small RAG client for the DuckDuckGo Instant Answer API.
 *
 * The API is used as a web information source, not as a vector database.
 * Results are kept short so they can be inserted into a mobile LLM prompt.
 */
class DuckDuckGoRagClient {
    companion object {
        private const val ENDPOINT = "https://api.duckduckgo.com/"
        private const val MAX_SNIPPET_CHARS = 500
    }

    fun search(query: String, maxResults: Int = 4): List<RagResult> {
        require(query.isNotBlank()) { "Search query must not be blank" }
        require(maxResults > 0) { "maxResults must be positive" }

        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$ENDPOINT?q=$encodedQuery&format=json&no_html=1&skip_disambig=0"
        val connection = URL(url).openConnection() as HttpURLConnection

        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "Mimi-Android/1.0")

            val status = connection.responseCode
            if (status !in 200..299) {
                throw IOException("DuckDuckGo API returned HTTP $status")
            }

            val json = connection.inputStream.bufferedReader().use { it.readText() }
            parse(json, maxResults)
        } finally {
            connection.disconnect()
        }
    }

    internal fun parse(json: String, maxResults: Int = 4): List<RagResult> {
        require(maxResults > 0) { "maxResults must be positive" }
        val root = JSONObject(json)
        val results = mutableListOf<RagResult>()

        addIfPresent(root.optString("Abstract", ""), root.optString("AbstractURL", ""), results)
        addIfPresent(root.optString("Answer", ""), "", results)
        addIfPresent(
            root.optString("Definition", ""),
            root.optString("DefinitionURL", ""),
            results,
        )

        listOf("RelatedTopics", "Topics", "Results").forEach { key ->
            root.optJSONArray(key)?.let { collectTopics(it, results) }
        }

        return results.distinctBy { it.url to it.snippet }.take(maxResults)
    }

    private fun collectTopics(array: JSONArray, results: MutableList<RagResult>) {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val nested = item.optJSONArray("Topics")
            if (nested != null) {
                collectTopics(nested, results)
                continue
            }

            val rawResult = item.optString("Result", "")
            val resultIsUrl = rawResult.startsWith("http://") || rawResult.startsWith("https://")
            val snippet = item.optString("Text", "").ifBlank {
                if (resultIsUrl) "" else rawResult
            }
            val url = item.optString("FirstURL", "")
                .ifBlank { item.optString("URL", "") }
                .ifBlank { if (resultIsUrl) rawResult else "" }
            addIfPresent(snippet, url, results)
        }
    }

    private fun addIfPresent(snippet: String, url: String, results: MutableList<RagResult>) {
        val cleanSnippet = snippet.trim()
        if (cleanSnippet.isBlank()) return

        val cleanUrl = url.trim()
        results += RagResult(
            title = cleanUrl.ifBlank { "検索結果" },
            snippet = cleanSnippet.take(MAX_SNIPPET_CHARS),
            url = cleanUrl,
        )
    }
}
