package com.mimi.localllm.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.math.ln

class RagDatabase(context: Context) : SQLiteOpenHelper(context, "mimi_rag.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE documents (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                source_name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE chunks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                doc_id INTEGER NOT NULL,
                content TEXT NOT NULL,
                FOREIGN KEY(doc_id) REFERENCES documents(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS chunks")
        db.execSQL("DROP TABLE IF EXISTS documents")
        onCreate(db)
    }

    fun addDocument(title: String, sourceName: String, rawText: String): Long {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) return -1L
        val chunks = splitIntoChunks(cleanText, chunkSize = 600, overlap = 100)

        val db = writableDatabase
        db.beginTransaction()
        try {
            val docValues = ContentValues().apply {
                put("title", title.ifBlank { "無題ドキュメント" })
                put("source_name", sourceName.ifBlank { "ローカル入力" })
                put("created_at", System.currentTimeMillis())
            }
            val docId = db.insert("documents", null, docValues)
            for (chunk in chunks) {
                val cv = ContentValues().apply {
                    put("doc_id", docId)
                    put("content", chunk)
                }
                db.insert("chunks", null, cv)
            }
            db.setTransactionSuccessful()
            return docId
        } finally {
            db.endTransaction()
        }
    }

    fun listDocuments(): List<RagDocument> {
        val result = mutableListOf<RagDocument>()
        val sql = """
            SELECT d.id, d.title, d.source_name, d.created_at, COUNT(c.id) AS chunk_count
            FROM documents d
            LEFT JOIN chunks c ON d.id = c.doc_id
            GROUP BY d.id
            ORDER BY d.created_at DESC
        """.trimIndent()
        readableDatabase.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    RagDocument(
                        id = cursor.getLong(0),
                        title = cursor.getString(1),
                        sourceName = cursor.getString(2),
                        createdAt = cursor.getLong(3),
                        chunkCount = cursor.getInt(4)
                    )
                )
            }
        }
        return result
    }

    fun deleteDocument(docId: Long) {
        writableDatabase.delete("documents", "id = ?", arrayOf(docId.toString()))
    }

    fun search(query: String, topK: Int = 3): List<RagChunk> {
        val terms = tokenizeForSearch(query)
        if (terms.isEmpty()) return emptyList()

        val allChunks = mutableListOf<RagChunk>()
        val sql = """
            SELECT c.id, c.doc_id, d.title, d.source_name, c.content
            FROM chunks c
            JOIN documents d ON d.id = c.doc_id
        """.trimIndent()
        readableDatabase.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                allChunks.add(
                    RagChunk(
                        id = cursor.getLong(0),
                        docId = cursor.getLong(1),
                        title = cursor.getString(2),
                        sourceName = cursor.getString(3),
                        content = cursor.getString(4)
                    )
                )
            }
        }
        if (allChunks.isEmpty()) return emptyList()

        val lowerContents = allChunks.map { it.content.lowercase() }
        val totalDocs = allChunks.size.toDouble()

        val scored = allChunks.mapIndexed { idx, chunk ->
            val text = lowerContents[idx]
            var score = 0.0
            for (term in terms) {
                val freq = countOccurrences(text, term)
                if (freq > 0) {
                    val df = lowerContents.count { it.contains(term) }.toDouble().coerceAtLeast(1.0)
                    val idf = ln((totalDocs + 1.0) / df) + 1.0
                    score += idf * (1.0 + ln(freq.toDouble()))
                }
            }
            chunk.copy(score = score)
        }

        return scored
            .filter { it.score > 0.0 }
            .sortedByDescending { it.score }
            .take(topK)
    }

    private fun countOccurrences(text: String, sub: String): Int {
        var count = 0
        var start = 0
        while (true) {
            val idx = text.indexOf(sub, start)
            if (idx < 0) break
            count++
            start = idx + sub.length
        }
        return count
    }

    private fun tokenizeForSearch(text: String): List<String> {
        val lower = text.lowercase()
        val words = lower
            .split(Regex("[\\s、。,.!?！？「」『』()（）\\[\\]{}:;\"']+"))
            .filter { it.length >= 2 }
        val bigrams = mutableListOf<String>()
        for (w in words) {
            if (w.length >= 3 && w.any { it.code > 127 }) {
                for (i in 0 until w.length - 1) {
                    bigrams.add(w.substring(i, i + 2))
                }
            }
        }
        return (words + bigrams).distinct()
    }

    companion object {
        fun splitIntoChunks(text: String, chunkSize: Int = 600, overlap: Int = 100): List<String> {
            val normalized = text.replace("\r\n", "\n").trim()
            if (normalized.length <= chunkSize) return listOf(normalized)

            val chunks = mutableListOf<String>()
            var start = 0
            while (start < normalized.length) {
                val end = (start + chunkSize).coerceAtMost(normalized.length)
                chunks.add(normalized.substring(start, end).trim())
                if (end == normalized.length) break
                start = (end - overlap).coerceAtLeast(start + 1)
            }
            return chunks.filter { it.isNotEmpty() }
        }
    }
}
