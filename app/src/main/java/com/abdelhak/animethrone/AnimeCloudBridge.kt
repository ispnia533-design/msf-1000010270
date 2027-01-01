package com.abdelhak.animethrone

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class LivePlayerInfo(
    val deviceId: String,
    val name: String,
    val model: String,
    val wins: Int,
    val matches: Int,
    val lastSeenMs: Long
)

data class AnimeServerConfig(
    val announcement: String = "",
    val maintenance: Boolean = false
)

data class ServerDashboard(
    val totalPlayers: Int = 0,
    val onlinePlayers: List<LivePlayerInfo> = emptyList(),
    val leaderboard: List<LivePlayerInfo> = emptyList(),
    val config: AnimeServerConfig = AnimeServerConfig()
)

object AnimeCloudBridge {
    private const val ONLINE_WINDOW_MS = 5 * 60 * 1000L

    private fun baseUrl(projectId: String): String =
        "https://firestore.googleapis.com/v1/projects/${projectId.trim()}/databases/(default)/documents"

    private fun httpJson(url: String, method: String = "GET", body: String? = null): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 7000
                readTimeout = 9000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", "AnimeThrone/1.1")
                if (body != null) {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to raw
        } catch (_: Exception) {
            -1 to ""
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun fsStr(v: String) = JSONObject().put("stringValue", v)
    private fun fsInt(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun fsBool(v: Boolean) = JSONObject().put("booleanValue", v)

    suspend fun pingPresence(
        projectId: String,
        deviceId: String,
        playerName: String,
        wins: Int,
        matches: Int
    ): Boolean = withContext(Dispatchers.IO) {
        if (projectId.isBlank()) return@withContext false
        val fields = JSONObject()
            .put("name", fsStr(playerName.trim().ifBlank { "لاعب" }))
            .put("model", fsStr("${Build.MANUFACTURER} ${Build.MODEL}".trim()))
            .put("wins", fsInt(wins.toLong()))
            .put("matches", fsInt(matches.toLong()))
            .put("lastSeenMs", fsInt(System.currentTimeMillis()))
        val body = JSONObject().put("fields", fields).toString()
        val (code, _) = httpJson("${baseUrl(projectId)}/players/$deviceId", "PATCH", body)
        code in 200..299
    }

    suspend fun fetchConfig(projectId: String): AnimeServerConfig = withContext(Dispatchers.IO) {
        if (projectId.isBlank()) return@withContext AnimeServerConfig()
        val (code, raw) = httpJson("${baseUrl(projectId)}/app_config/main")
        if (code !in 200..299 || raw.isBlank()) return@withContext AnimeServerConfig()
        runCatching {
            val f = JSONObject(raw).optJSONObject("fields") ?: return@runCatching AnimeServerConfig()
            AnimeServerConfig(
                announcement = f.optJSONObject("announcement")?.optString("stringValue", "").orEmpty(),
                maintenance = f.optJSONObject("maintenance")?.optBoolean("booleanValue", false) ?: false
            )
        }.getOrDefault(AnimeServerConfig())
    }

    suspend fun pushConfig(projectId: String, announcement: String, maintenance: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (projectId.isBlank()) return@withContext false
        val fields = JSONObject()
            .put("announcement", fsStr(announcement.trim()))
            .put("maintenance", fsBool(maintenance))
            .put("updatedAtMs", fsInt(System.currentTimeMillis()))
        val body = JSONObject().put("fields", fields).toString()
        val (code, _) = httpJson("${baseUrl(projectId)}/app_config/main", "PATCH", body)
        code in 200..299
    }

    suspend fun fetchDashboard(projectId: String): ServerDashboard? = withContext(Dispatchers.IO) {
        if (projectId.isBlank()) return@withContext null
        val (code, raw) = httpJson("${baseUrl(projectId)}/players?pageSize=100")
        if (code !in 200..299 || raw.isBlank()) return@withContext null
        val now = System.currentTimeMillis()
        val players = mutableListOf<LivePlayerInfo>()
        runCatching {
            val docs = JSONObject(raw).optJSONArray("documents") ?: return@runCatching
            for (i in 0 until docs.length()) {
                val doc = docs.getJSONObject(i)
                val fullName = doc.optString("name", "")
                val devId = fullName.substringAfterLast("/")
                val f = doc.optJSONObject("fields") ?: continue
                players.add(
                    LivePlayerInfo(
                        deviceId = devId,
                        name = f.optJSONObject("name")?.optString("stringValue", "لاعب") ?: "لاعب",
                        model = f.optJSONObject("model")?.optString("stringValue", "Android") ?: "Android",
                        wins = f.optJSONObject("wins")?.optString("integerValue", "0")?.toIntOrNull() ?: 0,
                        matches = f.optJSONObject("matches")?.optString("integerValue", "0")?.toIntOrNull() ?: 0,
                        lastSeenMs = f.optJSONObject("lastSeenMs")?.optString("integerValue", "0")?.toLongOrNull() ?: 0L
                    )
                )
            }
        }
        val online = players.filter { now - it.lastSeenMs <= ONLINE_WINDOW_MS }.sortedByDescending { it.lastSeenMs }
        val top = players.sortedByDescending { it.wins }.take(10)
        val cfg = fetchConfig(projectId)
        ServerDashboard(
            totalPlayers = players.size,
            onlinePlayers = online,
            leaderboard = top,
            config = cfg
        )
    }
}
