package com.ethiostudy.engine

import android.content.Context
import android.app.ActivityManager
import com.ethiostudy.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class NativeOfflineEngine(private val context: Context) : LocalStudyEngine {
    companion object {
        init {
            System.loadLibrary("offline-engine")
        }
    }

    private external fun loadModel(path: String): Boolean
    private external fun generate(prompt: String, callback: TokenCallback)

    private fun modelFile(): File =
        File(context.filesDir, "offline-model.gguf")

    fun supportedForDevice(): Boolean {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memory)
        return memory.totalMem >= 3_500_000_000L
    }

    override fun streamDraft(prompt: String, passIndex: Int): Flow<String> = flow {
        if (!supportedForDevice()) {
            throw IllegalStateException("This device has less than 4 GB of available memory")
        }
        val model = modelFile()
        if (!model.exists()) {
            throw IllegalStateException("Offline model is not installed")
        }
        if (!loadModel(model.absolutePath)) {
            throw IllegalStateException("Offline model could not be loaded")
        }

        val tokens = Channel<String>(Channel.UNLIMITED)
        val callback = object : TokenCallback {
            override fun onToken(token: String) {
                tokens.trySend(token)
            }
        }
        val generator = withContext(Dispatchers.IO) {
            generate(
                "You are Real Chat, a helpful general-purpose AI assistant. " +
                    "Answer accurately and clearly. Use structured Markdown headings, " +
                    "short paragraphs, bullet lists, and code blocks when useful.\n\n" +
                    "Question:\n$prompt",
                callback,
            )
        }
        tokens.close()
        for (token in tokens) emit(token)
    }.flowOn(Dispatchers.IO)

    fun modelInstalled(): Boolean = modelFile().exists() && modelFile().length() > 100_000_000

    suspend fun downloadModel(onProgress: (Int) -> Unit) {
        val destination = modelFile()
        val temporary = File(destination.parentFile, "${destination.name}.part")
        withContext(Dispatchers.IO) {
            val connection = URL(BuildConfig.OFFLINE_MODEL_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.inputStream.use { input ->
                temporary.outputStream().use { output ->
                    val total = connection.contentLengthLong
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var copied = 0L
                    var count: Int
                    while (input.read(buffer).also { count = it } != -1) {
                        output.write(buffer, 0, count)
                        copied += count
                        if (total > 0) onProgress(((copied * 100) / total).toInt())
                    }
                }
            }
            if (temporary.length() > 100_000_000) {
                temporary.copyTo(destination, overwrite = true)
                temporary.delete()
            } else {
                temporary.delete()
                throw IllegalStateException("Offline model download is incomplete")
            }
        }
    }

    fun deleteModel() {
        modelFile().delete()
    }

    interface TokenCallback {
        fun onToken(token: String)
    }
}
