package com.bharti.pro.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Gemini se baat (website gemini-lite.js jaisa). Key sirf is phone me (taale wali prefs), Firebase / GitHub me nahi.
 * Model ke naam badalte rehte hain: pehla na mile (404) to agla. thinkingLevel minimal; na maane to bina iske.
 */
object Gemini {
    val MODELS = listOf("gemini-3.1-flash-lite", "gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3-flash-preview")
    const val STRONG = "gemini-3.8-flash"
    private const val TIMEOUT = 20_000
    private var prefsC: SharedPreferences? = null
    private fun prefs(ctx: Context): SharedPreferences = prefsC ?: try {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(ctx, "bj_ai", key, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    } catch (_: Exception) { ctx.getSharedPreferences("bj_ai_plain", Context.MODE_PRIVATE) }.also { prefsC = it }

    fun hasKey(ctx: Context) = (prefs(ctx).getString("key", "") ?: "").isNotBlank()
    fun setKey(ctx: Context, k: String) { prefs(ctx).edit().putString("key", k.trim()).apply() }
    private fun bad(ctx: Context) = (prefs(ctx).getString("bad", "") ?: "").split(",").filter { it.isNotBlank() }.toMutableSet()
    private fun noThink(ctx: Context) = (prefs(ctx).getString("nothink", "") ?: "").split(",").filter { it.isNotBlank() }.toMutableSet()
    private fun noSchema(ctx: Context) = (prefs(ctx).getString("noschema", "") ?: "").split(",").filter { it.isNotBlank() }.toMutableSet()
    private fun addTo(ctx: Context, k: String, m: String) { val s = (prefs(ctx).getString(k, "") ?: "").split(",").filter { it.isNotBlank() }.toMutableSet(); s.add(m); prefs(ctx).edit().putString(k, s.joinToString(",")).apply() }

    class NoKey : Exception("NOKEY")
    var lastModel = ""; var lastMs = 0L

    private fun cleanJson(t: String): JSONObject = JSONObject(t.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())

    /** parts: JSONArray of {text} / {inline_data:{mime_type,data}} -> JSON jawab */
    suspend fun ask(ctx: Context, parts: JSONArray, schema: JSONObject? = null, model: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val key = prefs(ctx).getString("key", "") ?: ""
        if (key.isBlank()) throw NoKey()
        val badS = bad(ctx)
        val chain = if (model != null) listOf(model) else MODELS.filter { it !in badS }.ifEmpty { MODELS }
        var lastErr = "Gemini jawab nahi de paaya"
        for (m in chain) {
            var think = m !in noThink(ctx); var useSchema = schema != null && m !in noSchema(ctx)
            var tries = 0
            while (tries++ < 3) {
                val gen = JSONObject().put("temperature", 0).put("responseMimeType", "application/json").put("maxOutputTokens", 1024)
                if (think) gen.put("thinkingConfig", JSONObject().put("thinkingLevel", "minimal"))
                if (useSchema) gen.put("responseSchema", schema)
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts))).put("generationConfig", gen).toString()
                val t0 = System.currentTimeMillis()
                val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/" + java.net.URLEncoder.encode(m, "UTF-8") + ":generateContent").openConnection() as HttpURLConnection
                val code: Int; val text: String
                try {
                    conn.requestMethod = "POST"; conn.connectTimeout = TIMEOUT; conn.readTimeout = TIMEOUT; conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json"); conn.setRequestProperty("x-goog-api-key", key)
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    code = conn.responseCode
                    text = ((if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }) ?: ""
                } catch (e: SocketTimeoutException) {
                    if (useSchema) { useSchema = false; addTo(ctx, "noschema", m); continue }
                    lastErr = "Gemini jawab nahi de raha, dobara try karo"; break
                } catch (e: Exception) {
                    throw IllegalStateException("Internet / Gemini tak pahunch nahi paaye")
                } finally { conn.disconnect() }
                val j = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
                if (code in 200..299) {
                    lastModel = m; lastMs = System.currentTimeMillis() - t0
                    val cand = j.optJSONArray("candidates")?.optJSONObject(0)
                    val ps = cand?.optJSONObject("content")?.optJSONArray("parts")
                    val sb = StringBuilder()
                    if (ps != null) for (i in 0 until ps.length()) { val p = ps.optJSONObject(i) ?: continue; if (!p.optBoolean("thought")) sb.append(p.optString("text")) }
                    try { return@withContext cleanJson(sb.toString()) } catch (_: Exception) {
                        if (useSchema && cand?.optString("finishReason") == "MAX_TOKENS") { useSchema = false; addTo(ctx, "noschema", m); continue }
                        lastErr = "Gemini ka jawab samajh nahi aaya, dobara try karo"; break
                    }
                }
                val msg = j.optJSONObject("error")?.optString("message")?.ifBlank { null } ?: "HTTP $code"
                if (code == 400 && think && Regex("think", RegexOption.IGNORE_CASE).containsMatchIn(msg)) { think = false; addTo(ctx, "nothink", m); continue }
                if (code == 400 && useSchema && Regex("schema|response_?schema|nullable|enum", RegexOption.IGNORE_CASE).containsMatchIn(msg)) { useSchema = false; addTo(ctx, "noschema", m); continue }
                if (code == 404) { lastErr = "Model \"$m\" nahi mila"; if (model == null) addTo(ctx, "bad", m); break }
                if (code == 400 && Regex("API key", RegexOption.IGNORE_CASE).containsMatchIn(msg)) throw IllegalStateException("Gemini key galat hai. Sahi key daalo.")
                if (code == 403) throw IllegalStateException("Gemini key ko ijazat nahi mili ($msg)")
                if (code == 429) throw IllegalStateException("Gemini ki free limit poori ho gayi. Thodi der baad try karo.")
                lastErr = msg; break
            }
        }
        throw IllegalStateException(lastErr)
    }
}
