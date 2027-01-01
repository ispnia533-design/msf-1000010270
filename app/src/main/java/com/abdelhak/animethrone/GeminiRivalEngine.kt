package com.abdelhak.animethrone

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GeminiRivalEngine {
    val SUPPORTED_MODELS = listOf(
        "gemini-4-hydrogen",
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash"
    )

    suspend fun callGemini(apiKey: String, model: String, prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isBlank()) {
            return@withContext Result.failure(IllegalStateException("أدخل مفتاح Gemini API أولاً"))
        }
        val orderedModels = buildList {
            val chosen = model.trim().ifBlank { "gemini-4-hydrogen" }
            add(chosen)
            SUPPORTED_MODELS.forEach { if (it != chosen) add(it) }
        }
        var lastError = "تعذّر الاتصال بخادم Gemini"

        for (mdl in orderedModels) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$mdl:generateContent?key=$key"
            val body = JSONObject().put(
                "contents", JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            ).toString()

            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 9000
                    readTimeout = 16000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code in 200..299) {
                    val text = JSONObject(raw)
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        .orEmpty()
                        .replace(Regex("[*#`]+"), "")
                        .trim()
                    if (text.isNotBlank()) return@withContext Result.success(text)
                    lastError = "رد فارغ من $mdl"
                } else {
                    val msg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message", "").orEmpty()
                    }.getOrDefault("")
                    lastError = when (code) {
                        400 -> "HTTP 400: مفتاح غير صالح أو طلب مرفوض"
                        403 -> "HTTP 403: المفتاح ممنوع أو بدون صلاحية"
                        404 -> "HTTP 404: النموذج $mdl غير متاح"
                        429 -> "HTTP 429: تم تجاوز حد الاستخدام المؤقت"
                        else -> "HTTP $code ${msg.take(40)}"
                    }
                    // If model not found (404), auto-try next model!
                    if (code != 404) break
                }
            } catch (e: Exception) {
                lastError = "خطأ شبكة: ${e.javaClass.simpleName}"
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return@withContext Result.failure(RuntimeException(lastError))
    }

    suspend fun rivalReaction(
        settings: GameSettings,
        picked: AnimeCharacter,
        isPlayerPick: Boolean
    ): String {
        val prompt = """
            أنت ${settings.p2Name}، خصم في لعبة بطاقات فرق الأنمي، أسلوبك: ${settings.aiPersonality}.
            ${if (isPlayerPick) "اللاعب ${settings.p1Name} سحب للتو: ${picked.name} من أنمي ${picked.animeTitle} (قوة ${picked.power})." else "أنت سحبت للتو: ${picked.name} من أنمي ${picked.animeTitle} (قوة ${picked.power})."}
            اكتب رداً عربياً قصيراً وحماسياً (سطر واحد فقط، أقل من 16 كلمة، بدون نجوم أو تنسيق).
        """.trimIndent()
        return callGemini(settings.geminiApiKey, settings.geminiModel, prompt).getOrElse {
            if (isPlayerPick) {
                if (picked.power >= 94) "أوه! ${picked.name}؟ حظك اليوم قوي، لكن فريقي سيسحقك!"
                else "${picked.name} خيار لطيف... لكن المعركة ما زالت في صالحي!"
            } else {
                "جاء دوري! اخترت ${picked.name} — استعد للخسارة!"
            }
        }
    }

    suspend fun replyToPlayer(settings: GameSettings, userMsg: String): String {
        val prompt = """
            أنت ${settings.p2Name}، خصم ذكي في لعبة فرق الأنمي وأسلوبك: ${settings.aiPersonality}.
            اللاعب ${settings.p1Name} قال لك: "$userMsg".
            رد عليه بالعربية بأسلوب ممتع وتنافسي (سطر أو سطرين كحد أقصى).
        """.trimIndent()
        return callGemini(settings.geminiApiKey, settings.geminiModel, prompt).getOrElse {
            "أضف مفتاح Gemini صالح في غرفة المالك لتفعيل الحوار الكامل! (${it.message})"
        }
    }

    private fun teamTotalPower(team: List<AnimeCharacter>, captainBoost: Boolean): Int {
        if (team.isEmpty()) return 0
        val base = team.sumOf { it.power }
        if (!captainBoost) return base
        val captainExtra = (team.maxOf { it.power } * 0.5).toInt()
        return base + captainExtra
    }

    suspend fun judgeBattle(
        settings: GameSettings,
        p1Team: List<AnimeCharacter>,
        p2Team: List<AnimeCharacter>,
        audTeam: List<AnimeCharacter>
    ): BattleVerdict {
        val p1Base = teamTotalPower(p1Team, settings.captainBoost).coerceAtLeast(1) + (settings.ownerBonusPercent * 4)
        val p2Base = teamTotalPower(p2Team, settings.captainBoost).coerceAtLeast(1)
        val audBase = if (settings.audienceEnabled && audTeam.isNotEmpty()) teamTotalPower(audTeam, settings.captainBoost) else 0
        val total = (p1Base + p2Base + audBase).coerceAtLeast(1)
        val p1Pct = ((p1Base * 100.0) / total).toInt().coerceIn(5, 95)
        val audPct = if (audBase > 0) ((audBase * 100.0) / total).toInt().coerceIn(5, 90) else 0
        val p2Pct = (100 - p1Pct - audPct).coerceAtLeast(5)

        val winnerLabel = when {
            p1Pct >= p2Pct && p1Pct >= audPct -> settings.p1Name
            audPct > p1Pct && audPct >= p2Pct -> settings.audienceName
            else -> settings.p2Name
        }
        val mvp = (p1Team + p2Team + audTeam).maxByOrNull { it.power }?.name ?: "غير محدد"

        val p1Names = p1Team.joinToString("، ") { "${it.name} (${it.power})" }
        val p2Names = p2Team.joinToString("، ") { "${it.name} (${it.power})" }
        val audLine = if (settings.audienceEnabled && audTeam.isNotEmpty()) "\nفريق ${settings.audienceName}: ${audTeam.joinToString("، ") { "${it.name} (${it.power})" }}" else ""

        val prompt = """
            أنت حكم أسطوري لمعركة فرق الأنمي. اكتب تحليلاً عربياً حماسياً ومختصراً (3 إلى 4 أسطر فقط، بدون نجوم) لمواجهة:
            فريق ${settings.p1Name}: $p1Names
            فريق ${settings.p2Name}: $p2Names$audLine
            الفائز المتوقع حسابياً: $winnerLabel. اذكر سبب التفوق ونجم المباراة ($mvp).
        """.trimIndent()

        val aiRes = callGemini(settings.geminiApiKey, settings.geminiModel, prompt)
        val summary = aiRes.getOrElse {
            "معركة نارية! تفوّق فريق $winnerLabel بفضل توازن القوة والمهارات الفردية، وكان النجم الأبرز في الساحة هو $mvp."
        }
        return BattleVerdict(winnerLabel, p1Pct, p2Pct, audPct, mvp, summary, aiRes.isSuccess)
    }
}
