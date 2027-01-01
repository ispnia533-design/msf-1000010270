package com.abdelhak.animethrone

import android.content.Context
import org.json.JSONArray
import java.util.UUID

enum class TeamSide { PLAYER_1, AUDIENCE, PLAYER_2 }

enum class Rarity(val label: String, val basePower: Int, val colorHex: Long) {
    LEGENDARY("أسطوري", 96, 0xFFF5B942),
    EPIC("ملحمي", 86, 0xFFA855F7),
    RARE("نادر", 76, 0xFF38BDF8),
    COMMON("عادي", 66, 0xFF10D98D)
}

data class AnimeCharacter(
    val id: String,
    val name: String,
    val animeTitle: String,
    val imageUrl: String = "",
    val favourites: Int = 0,
    val rarity: Rarity = Rarity.RARE,
    val power: Int = rarity.basePower
)

data class RivalChatMsg(
    val sender: String,
    val text: String,
    val isAi: Boolean
)

data class BattleVerdict(
    val winnerLabel: String,
    val p1Percent: Int,
    val p2Percent: Int,
    val audPercent: Int,
    val mvpName: String,
    val summary: String,
    val usedAi: Boolean
)

data class GameSettings(
    val p1Name: String = "حمودة",
    val p2Name: String = "عماد (AI)",
    val audienceName: String = "الجمهور",
    val audienceEnabled: Boolean = true,
    val vsAi: Boolean = true,
    val slotsPerTeam: Int = 6,
    val aiPersonality: String = "مغرور",
    val gems: Int = 250,
    val xrayPeek: Boolean = false,
    val unlimitedRerolls: Boolean = false,
    val ssrBoost: Boolean = false,
    val captainBoost: Boolean = true,
    val ownerBonusPercent: Int = 0,
    val poolMode: String = "الكل",
    val firebaseProjectId: String = "",
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-4-hydrogen",
    val difficulty: Int = 1,
    val wins: Int = 0,
    val matchesPlayed: Int = 0
)

object GameStore {
    const val OWNER_PASSWORD = "Pazoka45"
    private const val PREF = "anime_throne_prefs_v1"
    private const val KEY_HIST = "match_history_json"
    private const val KEY_DEV_ID = "device_uid"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getDeviceId(ctx: Context): String {
        val p = sp(ctx)
        val cur = p.getString(KEY_DEV_ID, "") ?: ""
        if (cur.isNotBlank()) return cur
        val fresh = "at_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        p.edit().putString(KEY_DEV_ID, fresh).apply()
        return fresh
    }

    fun getMatchHistory(ctx: Context): List<String> {
        val raw = sp(ctx).getString(KEY_HIST, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList { for (i in 0 until arr.length()) add(arr.getString(i)) }
        }.getOrDefault(emptyList())
    }

    fun appendMatchHistory(ctx: Context, entry: String) {
        val updated = (listOf(entry.trim()) + getMatchHistory(ctx)).take(10)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        sp(ctx).edit().putString(KEY_HIST, arr.toString()).apply()
    }

    fun clearMatchHistory(ctx: Context) {
        sp(ctx).edit().remove(KEY_HIST).apply()
    }

    fun load(ctx: Context): GameSettings {
        val p = sp(ctx)
        val savedModel = (p.getString("gemini_model", "gemini-4-hydrogen") ?: "gemini-4-hydrogen").let {
            if (it == "gemini-2.5-flash" || it == "gemini-2.0-flash" || it.isBlank()) "gemini-4-hydrogen" else it
        }
        return GameSettings(
            p1Name = p.getString("p1", "حمودة") ?: "حمودة",
            p2Name = p.getString("p2", "عماد (AI)") ?: "عماد (AI)",
            audienceName = p.getString("aud_name", "الجمهور") ?: "الجمهور",
            audienceEnabled = p.getBoolean("aud_on", true),
            vsAi = p.getBoolean("vs_ai", true),
            slotsPerTeam = p.getInt("slots", 6).let { if (it == 3) 3 else 6 },
            aiPersonality = p.getString("ai_pers", "مغرور") ?: "مغرور",
            gems = p.getInt("gems", 250),
            xrayPeek = p.getBoolean("xray", false),
            unlimitedRerolls = p.getBoolean("unlim_reroll", false),
            ssrBoost = p.getBoolean("ssr_boost", false),
            captainBoost = p.getBoolean("captain_boost", true),
            ownerBonusPercent = p.getInt("owner_bonus", 0),
            poolMode = p.getString("pool_mode", "الكل") ?: "الكل",
            firebaseProjectId = p.getString("fb_project_id", "") ?: "",
            geminiApiKey = p.getString("gemini_key", "") ?: "",
            geminiModel = savedModel,
            difficulty = p.getInt("difficulty", 1),
            wins = p.getInt("wins", 0),
            matchesPlayed = p.getInt("matches", 0)
        )
    }

    fun save(ctx: Context, s: GameSettings) {
        sp(ctx).edit()
            .putString("p1", s.p1Name.trim().ifBlank { "اللاعب 1" })
            .putString("p2", s.p2Name.trim().ifBlank { "الخصم" })
            .putString("aud_name", s.audienceName.trim().ifBlank { "الجمهور" })
            .putBoolean("aud_on", s.audienceEnabled)
            .putBoolean("vs_ai", s.vsAi)
            .putInt("slots", if (s.slotsPerTeam == 3) 3 else 6)
            .putString("ai_pers", s.aiPersonality)
            .putInt("gems", s.gems.coerceAtLeast(0))
            .putBoolean("xray", s.xrayPeek)
            .putBoolean("unlim_reroll", s.unlimitedRerolls)
            .putBoolean("ssr_boost", s.ssrBoost)
            .putBoolean("captain_boost", s.captainBoost)
            .putInt("owner_bonus", s.ownerBonusPercent.coerceIn(0, 40))
            .putString("pool_mode", s.poolMode)
            .putString("fb_project_id", s.firebaseProjectId.trim())
            .putString("gemini_key", s.geminiApiKey.trim())
            .putString("gemini_model", s.geminiModel.trim().ifBlank { "gemini-4-hydrogen" })
            .putInt("difficulty", s.difficulty)
            .putInt("wins", s.wins)
            .putInt("matches", s.matchesPlayed)
            .apply()
    }
}

/** قوة الفريق: البطاقات + بونص القائد + تآزر (+5 لكل بطاقة إضافية من نفس الأنمي) */
fun teamScore(team: List<AnimeCharacter>, captainBoost: Boolean): Int {
    if (team.isEmpty()) return 0
    val captain = if (captainBoost) (team.maxOf { it.power } * 0.5).toInt() else 0
    val synergy = team.groupBy { it.animeTitle }.values.sumOf { (it.size - 1) * 5 }
    return team.sumOf { it.power } + captain + synergy
}
