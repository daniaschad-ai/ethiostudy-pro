package com.ethiostudy.engine

import com.ethiostudy.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

interface LocalStudyEngine {
    fun streamDraft(prompt: String, passIndex: Int): Flow<String>
}

class CloudStudyEngine : LocalStudyEngine {
    override fun streamDraft(prompt: String, passIndex: Int): Flow<String> = flow {
        val baseUrl = BuildConfig.STUDY_ENGINE_BASE_URL.trimEnd('/')
        if (baseUrl.contains("ethiostudy.example")) {
            throw IllegalStateException("Cloud study endpoint is not configured")
        }

        val connection = URL("$baseUrl/api/study/stream").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "text/event-stream")
        connection.connectTimeout = 10_000
        connection.readTimeout = 60_000
        connection.doOutput = true

        val payload = JSONObject()
            .put("prompt", prompt)
            .put("pass_index", passIndex)
        connection.outputStream.use { it.write(payload.toString().toByteArray()) }

        val responseCode = connection.responseCode
        if (responseCode !in 200..299) {
            connection.disconnect()
            throw IllegalStateException("Cloud study request failed")
        }

        BufferedReader(InputStreamReader(connection.inputStream)).use { reader ->
            reader.lineSequence().forEach { line ->
                if (!line.startsWith("data:", ignoreCase = true)) return@forEach
                val data = line.substringAfter(':').trim()
                if (data.isBlank() || data == "[DONE]") return@forEach
                val text = runCatching {
                    val json = JSONObject(data)
                    json.optString("text")
                        .ifBlank { json.optJSONObject("delta")?.optString("content").orEmpty() }
                        .ifBlank { json.optString("content") }
                }.getOrElse { data }
                if (text.isNotBlank()) emit(text)
            }
        }
        connection.disconnect()
    }
}

class HybridStudyEngine(
    private val local: LocalStudyEngine,
    private val cloud: LocalStudyEngine = CloudStudyEngine(),
) : LocalStudyEngine {
    override fun streamDraft(prompt: String, passIndex: Int): Flow<String> = flow {
        var received = false
        try {
            cloud.streamDraft(prompt, passIndex).collect {
                received = true
                emit(it)
            }
        } catch (_: Exception) {
            if (!received) {
                local.streamDraft(prompt, passIndex).collect { emit(it) }
            }
        }
    }
}
