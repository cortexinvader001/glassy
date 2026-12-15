package com.glass.launcher.assistant

import android.os.SystemClock
import com.glass.launcher.data.ApiKeyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class AiException(message: String) : Exception(message)

private class HttpError(val code: Int, val body: String) : Exception("HTTP $code")

/**
 * Talks to any OpenAI-compatible /chat/completions endpoint (Agnes AI by default).
 *
 * Key routing: every request starts on the next enabled key (round-robin, which spreads load and
 * helps with per-key rate limits). If a key is rate-limited (429), rejected (401/403) or the server
 * errors, that key is put on a cool-down and the request is retried on the next key.
 */
class AiClient(private val keys: ApiKeyRepository) {
    private var cursor = 0
    private val cooldownUntil = ConcurrentHashMap<String, Long>()

    suspend fun chat(baseUrl: String, model: String, messages: List<Pair<String, String>>): String =
        withContext(Dispatchers.IO) {
            val usable = keys.keys.value.filter { it.enabled && it.key.isNotBlank() }
            if (usable.isEmpty()) throw AiException("No API key yet. Open Settings (home long-press or the drawer's gear) and add one under “assistant”.")

            val now = SystemClock.elapsedRealtime()
            val start = cursor % usable.size
            cursor = (cursor + 1) % usable.size
            val ordered = List(usable.size) { usable[(start + it) % usable.size] }
            val ready = ordered.filter { (cooldownUntil[it.id] ?: 0L) <= now }
            val candidates = if (ready.isEmpty()) ordered else ready

            val body = buildBody(model, messages)
            var lastError = "The AI request failed."
            for (k in candidates) {
                try {
                    return@withContext extract(post(baseUrl, k.key, body))
                } catch (e: HttpError) {
                    when (e.code) {
                        429 -> { cooldownUntil[k.id] = now + 60_000; lastError = "Rate limit reached on all keys. Try again in a minute, or add another key." }
                        401, 403 -> { cooldownUntil[k.id] = now + 600_000; lastError = "The API key was rejected. Check it in Settings." }
                        in 500..599 -> { cooldownUntil[k.id] = now + 15_000; lastError = "The AI service had an error (${e.code}). Try again." }
                        else -> throw AiException("The AI service rejected the request (${e.code}). ${e.body}")
                    }
                } catch (e: IOException) {
                    cooldownUntil[k.id] = now + 10_000
                    lastError = "Can't reach the AI service. Check your connection."
                }
            }
            throw AiException(lastError)
        }

    private fun buildBody(model: String, messages: List<Pair<String, String>>): String {
        val arr = JSONArray()
        messages.forEach { (role, content) -> arr.put(JSONObject().put("role", role).put("content", content)) }
        return JSONObject()
            .put("model", model)
            .put("messages", arr)
            .put("temperature", 0.3)
            .put("stream", false)
            .toString()
    }

    private fun post(baseUrl: String, apiKey: String, body: String): String {
        val conn = URL(baseUrl.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpError(code, text.take(300))
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun extract(raw: String): String {
        val content = try {
            JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "")
        } catch (e: Exception) {
            throw AiException("The AI service sent a reply I couldn't read.")
        }
        if (content.isBlank()) throw AiException("The AI returned an empty reply.")
        return content
    }
}
