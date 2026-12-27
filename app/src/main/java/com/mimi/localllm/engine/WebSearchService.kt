package com.mimi.localllm.engine

import com.mimi.localllm.data.Citation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val pageExcerpt: String
) {
    fun toCitation(): Citation = Citation(
        title = title,
        source = url,
        isWeb = true,
        snippet = snippet
    )
}

class WebSearchService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun search(query: String, maxResults: Int = 3): List<WebSearchResult> =
        withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val searchUrl = "https://html.duckduckgo.com/html/?q=$encoded"
                val request = Request.Builder()
                    .url(searchUrl)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                    )
                    .build()

                val html = client.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) return@withContext emptyList()
                    res.body?.string().orEmpty()
                }
                if (html.isBlank()) return@withContext emptyList()

                val doc = Jsoup.parse(html)
                val elements = doc.select("div.result")
                val results = mutableListOf<WebSearchResult>()

                for (el in elements) {
                    if (results.size >= maxResults) break
                    val a = el.selectFirst("a.result__a") ?: continue
                    val title = a.text().trim()
                    val rawHref = a.attr("href").trim()
                    val href = resolveDuckDuckGoUrl(rawHref)
                    val snippet = el.selectFirst("a.result__snippet")?.text()?.trim()
                        ?: el.selectFirst(".result__snippet")?.text()?.trim().orEmpty()
                    if (title.isBlank() || href.isBlank()) continue

                    val excerpt = fetchPageExcerpt(href)
                    results.add(
                        WebSearchResult(
                            title = title,
                            url = href,
                            snippet = snippet,
                            pageExcerpt = excerpt.ifBlank { snippet }
                        )
                    )
                }
                results
            } catch (_: Exception) {
                emptyList()
            }
        }

    private fun resolveDuckDuckGoUrl(raw: String): String {
        val normalized = when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> "https://duckduckgo.com$raw"
            else -> raw
        }
        val uddgIndex = normalized.indexOf("uddg=")
        if (uddgIndex >= 0) {
            val encoded = normalized.substring(uddgIndex + 5).substringBefore("&")
            return try {
                val decoded = URLDecoder.decode(encoded, "UTF-8")
                if (decoded.startsWith("http")) decoded else ""
            } catch (_: Exception) {
                ""
            }
        }
        return if (normalized.startsWith("http")) normalized else ""
    }

    private fun fetchPageExcerpt(url: String, maxChars: Int = 900): String {
        return try {
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                )
                .build()
            val body = client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return ""
                res.body?.string().orEmpty()
            }
            if (body.isBlank()) return ""
            val doc = Jsoup.parse(body)
            doc.select("script, style, nav, footer, header, noscript").remove()
            val text = doc.body()?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (text.length > maxChars) text.substring(0, maxChars) + "..." else text
        } catch (_: Exception) {
            ""
        }
    }
}
