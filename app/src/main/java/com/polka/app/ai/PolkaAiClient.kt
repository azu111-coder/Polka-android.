package com.polka.app.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class PolkaAiItem(
    val name: String,
    val quantity: Double,
    val unit: String,
    val zone: String
)

data class PolkaAiAction(
    val type: String,
    val itemName: String,
    val quantity: Double,
    val unit: String,
    val zone: String? = null,
    val sourceZone: String? = null,
    val destinationZone: String? = null
)

data class PolkaAiAnswer(
    val reply: String,
    val action: PolkaAiAction? = null
)

object PolkaAiClient {
    private const val BASE_URL = "https://eooxqqxugoauzfqgvink.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_6As_P-WyX1qmbC3fvYAg1Q_mujIYWud"
    private const val PREFS = "polka_ai_session"

    suspend fun ask(
        context: Context,
        message: String,
        inventory: List<PolkaAiItem>
    ): PolkaAiAnswer = withContext(Dispatchers.IO) {
        var token = getAccessToken(context)
        var response = callAssistant(token, message, inventory)
        if (response.code == 401) {
            token = refreshSession(context) ?: signInAnonymously(context)
            response = callAssistant(token, message, inventory)
        }
        if (response.code !in 200..299) {
            val error = runCatching { JSONObject(response.body).optString("message") }.getOrNull()
            throw IllegalStateException(error?.takeIf { it.isNotBlank() } ?: "ИИ пока недоступен. Попробуй позже.")
        }
        val root = JSONObject(response.body)
        val actionJson = root.optJSONObject("action")
        val action = actionJson?.let {
            PolkaAiAction(
                type = it.optString("type"),
                itemName = it.optString("itemName"),
                quantity = it.optDouble("quantity", 1.0),
                unit = it.optString("unit", "шт."),
                zone = it.optString("zone").takeIf { value -> value.isNotBlank() },
                sourceZone = it.optString("sourceZone").takeIf(String::isNotBlank),
                destinationZone = it.optString("destinationZone").takeIf(String::isNotBlank)
            )
        }
        PolkaAiAnswer(root.optString("reply", "Я на связи."), action)
    }

    private fun getAccessToken(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val access = prefs.getString("access_token", null)
        val expiresAt = prefs.getLong("expires_at", 0L)
        if (!access.isNullOrBlank() && expiresAt > System.currentTimeMillis() / 1000L + 90L) return access
        return refreshSession(context) ?: signInAnonymously(context)
    }

    private fun refreshSession(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val refresh = prefs.getString("refresh_token", null) ?: return null
        val response = request(
            "$BASE_URL/auth/v1/token?grant_type=refresh_token",
            "POST",
            mapOf("apikey" to PUBLISHABLE_KEY),
            JSONObject().put("refresh_token", refresh).toString()
        )
        if (response.code !in 200..299) {
            prefs.edit().clear().apply()
            return null
        }
        return saveSession(context, response.body)
    }

    private fun signInAnonymously(context: Context): String {
        val response = request(
            "$BASE_URL/auth/v1/signup",
            "POST",
            mapOf("apikey" to PUBLISHABLE_KEY),
            JSONObject().put("data", JSONObject().put("app", "polka-android")).toString()
        )
        if (response.code !in 200..299) {
            val detail = runCatching {
                val json = JSONObject(response.body)
                json.optString("msg").ifBlank { json.optString("message") }
            }.getOrNull()
            throw IllegalStateException(
                detail?.takeIf { it.isNotBlank() }
                    ?: "Не удалось создать защищённую сессию Полки. Проверь настройки анонимного входа Supabase."
            )
        }
        return saveSession(context, response.body)
    }

    private fun saveSession(context: Context, body: String): String {
        val json = JSONObject(body)
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        if (access.isBlank() || refresh.isBlank()) {
            throw IllegalStateException("Сервер не выдал сессию. Повтори попытку.")
        }
        val expiresAt = json.optLong("expires_at").takeIf { it > 0L }
            ?: (System.currentTimeMillis() / 1000L + json.optLong("expires_in", 3600L))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("access_token", access)
            .putString("refresh_token", refresh)
            .putLong("expires_at", expiresAt)
            .apply()
        return access
    }

    private data class HttpResult(val code: Int, val body: String)

    private fun callAssistant(
        token: String,
        message: String,
        inventory: List<PolkaAiItem>
    ): HttpResult {
        val items = JSONArray()
        inventory.take(100).forEach { item ->
            items.put(
                JSONObject()
                    .put("name", item.name.take(100))
                    .put("quantity", item.quantity)
                    .put("unit", item.unit.take(20))
                    .put("zone", item.zone.take(40))
            )
        }
        val payload = JSONObject()
            .put("message", message)
            .put("inventory", items)
            .put("locale", "ru")
        return request(
            "$BASE_URL/functions/v1/polka-assistant",
            "POST",
            mapOf(
                "apikey" to PUBLISHABLE_KEY,
                "Authorization" to "Bearer $token"
            ),
            payload.toString()
        )
    }

    private fun request(
        address: String,
        method: String,
        headers: Map<String, String>,
        body: String
    ): HttpResult {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        return try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResult(code, text)
        } finally {
            connection.disconnect()
        }
    }
}
