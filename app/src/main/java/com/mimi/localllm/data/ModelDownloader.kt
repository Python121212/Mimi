package com.mimi.localllm.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class ModelDownloader(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun modelsDir(): File = File(context.filesDir, "models").apply { mkdirs() }

    fun fileFor(spec: ModelSpec): File = File(modelsDir(), spec.fileName)

    fun resolvePath(spec: ModelSpec, settingsStore: SettingsStore): String? {
        val custom = settingsStore.getCustomModelPath(spec.id)
        if (!custom.isNullOrBlank() && File(custom).exists()) return custom
        val defaultFile = fileFor(spec)
        return if (defaultFile.exists() && defaultFile.length() > 0L) defaultFile.absolutePath else null
    }

    suspend fun download(
        spec: ModelSpec,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        isCancelled: () -> Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        val target = fileFor(spec)
        val tmp = File(modelsDir(), "${spec.fileName}.part")
        try {
            val request = Request.Builder()
                .url(spec.downloadUrl)
                .header("User-Agent", "MimiLocalLLM/0.1")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${response.code}: ${response.message}")
                    )
                }
                val body = response.body ?: return@withContext Result.failure(
                    IllegalStateException("レスポンスが空です")
                )
                val total = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (isCancelled()) {
                                tmp.delete()
                                return@withContext Result.failure(InterruptedException("キャンセルされました"))
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            Result.success(target)
        } catch (e: Exception) {
            tmp.delete()
            Result.failure(e)
        }
    }

    fun delete(spec: ModelSpec, settingsStore: SettingsStore) {
        fileFor(spec).delete()
        settingsStore.setCustomModelPath(spec.id, null)
    }
}
