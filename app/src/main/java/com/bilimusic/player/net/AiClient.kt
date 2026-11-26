package com.bilimusic.player.net

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * OpenAI 兼容端点（默认 ai.zicyun.cn/v1，wire_api = responses）。
 * 只用于「标题 → 歌曲名」纠错，不保存用户数据。
 */
object AiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun complete(
        baseUrl: String,
        apiKey: String,
        model: String,
        actor: String,
        prompt: String
    ): String? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        val base = baseUrl.trimEnd('/')

        val responses = runCatching {
            val body = JsonObject().apply {
                addProperty("model", model)
                addProperty("input", prompt)
                addProperty("store", false)
            }
            post("$base/responses", apiKey, actor, body.toString())
        }.getOrNull()
        if (!responses.isNullOrBlank()) {
            parseResponses(responses)?.let { return@withContext it }
        }

        // 兼容只支持 chat/completions 的部署
        val chat = runCatching {
            val body = JsonObject().apply {
                addProperty("model", model)
                add("messages", JsonParser.parseString(
                    """[{"role":"user","content":${escape(prompt)}}]"""
                ))
                addProperty("store", false)
            }
            post("$base/chat/completions", apiKey, actor, body.toString())
        }.getOrNull()
        if (!chat.isNullOrBlank()) parseChat(chat) else null
    }

    private fun post(url: String, apiKey: String, actor: String, body: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("x-openai-actor-authorization", actor)
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            com.bilimusic.player.util.Diag.log("ai http=${response.code} url=$url")
            if (response.isSuccessful) text else null
        }
    }

    private fun parseResponses(raw: String): String? {
        val json = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: return null
        json.get("output_text")?.takeIf { it.isJsonPrimitive }?.asString
            ?.takeIf { it.isNotBlank() }?.let { return it }
        val output = json.getAsJsonArray("output") ?: return null
        for (item in output) {
            if (!item.isJsonObject) continue
            val content = item.asJsonObject.getAsJsonArray("content") ?: continue
            for (part in content) {
                if (!part.isJsonObject) continue
                val text = part.asJsonObject.get("text")?.takeIf { it.isJsonPrimitive }?.asString
                if (!text.isNullOrBlank()) return text
            }
        }
        return null
    }

    private fun parseChat(raw: String): String? {
        val json = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: return null
        val choices = json.getAsJsonArray("choices") ?: return null
        val first = choices.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val message = first.getAsJsonObject("message") ?: return null
        return message.get("content")?.takeIf { it.isJsonPrimitive }?.asString
    }

    private fun escape(text: String): String =
        com.google.gson.Gson().toJson(text)
}
