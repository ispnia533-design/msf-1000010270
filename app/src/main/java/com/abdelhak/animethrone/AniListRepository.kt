package com.abdelhak.animethrone

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import java.util.Collections
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

object AniListRepository {
    private val bitmapCache = ConcurrentHashMap<String, Bitmap>()
    private val pool = mutableListOf<AnimeCharacter>()

    private fun rarityFromFavs(favs: Int): Rarity = when {
        favs >= 18000 -> Rarity.LEGENDARY
        favs >= 6500 -> Rarity.EPIC
        favs >= 2200 -> Rarity.RARE
        else -> Rarity.COMMON
    }

    private fun powerFromFavs(favs: Int): Int {
        val r = rarityFromFavs(favs)
        val bonus = ((favs % 3000) / 300).coerceIn(0, 9)
        return (r.basePower + bonus).coerceIn(60, 100)
    }

    val offlineFallback: List<AnimeCharacter> = listOf(
        AnimeCharacter("off_1", "Goku", "Dragon Ball", "", 48000, Rarity.LEGENDARY, 99),
        AnimeCharacter("off_2", "Naruto Uzumaki", "Naruto", "", 46000, Rarity.LEGENDARY, 98),
        AnimeCharacter("off_3", "Monkey D. Luffy", "One Piece", "", 55000, Rarity.LEGENDARY, 99),
        AnimeCharacter("off_4", "Satoru Gojo", "Jujutsu Kaisen", "", 44000, Rarity.LEGENDARY, 98),
        AnimeCharacter("off_5", "Levi Ackerman", "Attack on Titan", "", 52000, Rarity.LEGENDARY, 97),
        AnimeCharacter("off_6", "Roronoa Zoro", "One Piece", "", 41000, Rarity.LEGENDARY, 96),
        AnimeCharacter("off_7", "Sasuke Uchiha", "Naruto", "", 36000, Rarity.LEGENDARY, 95),
        AnimeCharacter("off_8", "Itachi Uchiha", "Naruto", "", 43000, Rarity.LEGENDARY, 97),
        AnimeCharacter("off_9", "Ichigo Kurosaki", "Bleach", "", 31000, Rarity.LEGENDARY, 95),
        AnimeCharacter("off_10", "Eren Yeager", "Attack on Titan", "", 38000, Rarity.LEGENDARY, 96),
        AnimeCharacter("off_11", "Saitama", "One Punch Man", "", 35000, Rarity.LEGENDARY, 99),
        AnimeCharacter("off_12", "Killua Zoldyck", "Hunter x Hunter", "", 42000, Rarity.LEGENDARY, 95),
        AnimeCharacter("off_13", "Vegeta", "Dragon Ball", "", 29000, Rarity.LEGENDARY, 96),
        AnimeCharacter("off_14", "Madara Uchiha", "Naruto", "", 24000, Rarity.LEGENDARY, 97),
        AnimeCharacter("off_15", "Sung Jin-Woo", "Solo Leveling", "", 32000, Rarity.LEGENDARY, 97),
        AnimeCharacter("off_16", "Asta", "Black Clover", "", 18000, Rarity.EPIC, 89),
        AnimeCharacter("off_17", "Yami Sukehiro", "Black Clover", "", 19000, Rarity.EPIC, 90),
        AnimeCharacter("off_18", "Tanjiro Kamado", "Demon Slayer", "", 21000, Rarity.EPIC, 88),
        AnimeCharacter("off_19", "Ryomen Sukuna", "Jujutsu Kaisen", "", 25000, Rarity.LEGENDARY, 97),
        AnimeCharacter("off_20", "Trafalgar Law", "One Piece", "", 23000, Rarity.LEGENDARY, 93),
        AnimeCharacter("off_21", "Shanks", "One Piece", "", 22000, Rarity.LEGENDARY, 96),
        AnimeCharacter("off_22", "Kakashi Hatake", "Naruto", "", 34000, Rarity.LEGENDARY, 93),
        AnimeCharacter("off_23", "Erwin Smith", "Attack on Titan", "", 16000, Rarity.EPIC, 89),
        AnimeCharacter("off_24", "Mikasa Ackerman", "Attack on Titan", "", 26000, Rarity.LEGENDARY, 92),
        AnimeCharacter("off_25", "Yuta Okkotsu", "Jujutsu Kaisen", "", 17000, Rarity.EPIC, 92),
        AnimeCharacter("off_26", "Todoroki Shoto", "My Hero Academia", "", 18500, Rarity.EPIC, 88),
        AnimeCharacter("off_27", "Izuku Midoriya", "My Hero Academia", "", 19500, Rarity.EPIC, 89),
        AnimeCharacter("off_28", "Gon Freecss", "Hunter x Hunter", "", 21500, Rarity.EPIC, 91),
        AnimeCharacter("off_29", "Hisoka Morow", "Hunter x Hunter", "", 24500, Rarity.LEGENDARY, 92),
        AnimeCharacter("off_30", "Jiraiya", "Naruto", "", 20500, Rarity.EPIC, 91)
    )

    @Volatile private var animePool: List<AnimeCharacter> = emptyList()

    fun useRandom() { animePool = emptyList() }

    /** يحمّل شخصيات أنمي واحد. يرجع عددها، أو 0 إذا فشل */
    suspend fun useAnime(query: String): Int = withContext(Dispatchers.IO) {
        if (query.none { it in '\u0600'..'\u06FF' }) return@withContext loadAnime(query)
        for (title in englishTitles(query)) {
            val n = loadAnime(title)
            if (n > 0) return@withContext n
        }
        0
    }

    /** يحوّل الاسم العربي إلى أسماء إنجليزية عبر ويكي بيانات (مجاني وبدون مفتاح) */
    private fun englishTitles(arabic: String): List<String> = runCatching {
        fun get(url: String): JSONObject {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 7000
            c.readTimeout = 9000
            c.setRequestProperty("User-Agent", "AnimeThrone/1.2")
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        }
        val api = "https://www.wikidata.org/w/api.php?format=json"
        val text = java.net.URLEncoder.encode(arabic.trim(), "UTF-8")
        val found = get("$api&action=wbsearchentities&language=ar&type=item&limit=5&search=$text").getJSONArray("search")
        val ids = (0 until found.length()).map { found.getJSONObject(it).getString("id") }
        val items = get("$api&action=wbgetentities&props=labels&languages=en&ids=${ids.joinToString("%7C")}").getJSONObject("entities")
        ids.mapNotNull { items.getJSONObject(it).optJSONObject("labels")?.optJSONObject("en")?.optString("value") }.distinct()
    }.getOrDefault(emptyList())

    private suspend fun loadAnime(title: String): Int = withContext(Dispatchers.IO) {
        val list = (1..2).map { pg -> async { fetchAnimePage(title, pg) } }.awaitAll()
            .flatten().distinctBy { it.name.lowercase() }
        if (list.size >= 12) { animePool = list; list.size } else 0
    }

    private fun fetchAnimePage(title: String, page: Int): List<AnimeCharacter> = runCatching {
        val q = "query(\$s:String,\$p:Int){Media(search:\$s,type:ANIME,sort:POPULARITY_DESC){title{romaji} characters(sort:FAVOURITES_DESC,page:\$p,perPage:25){nodes{id name{full} favourites image{large}}}}}"
        val body = JSONObject().put("query", q)
            .put("variables", JSONObject().put("s", title).put("p", page)).toString()
        val conn = URL("https://graphql.anilist.co").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 7000
        conn.readTimeout = 9000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toByteArray()) }
        val media = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            .getJSONObject("data").getJSONObject("Media")
        val anime = media.getJSONObject("title").optString("romaji", title)
        val nodes = media.getJSONObject("characters").getJSONArray("nodes")
        (0 until nodes.length()).map { i ->
            val o = nodes.getJSONObject(i)
            val favs = o.optInt("favourites")
            AnimeCharacter("al_${o.getInt("id")}", o.getJSONObject("name").getString("full"), anime,
                o.optJSONObject("image")?.optString("large").orEmpty(), favs, rarityFromFavs(favs), powerFromFavs(favs))
        }
    }.getOrDefault(emptyList())

    fun poolSize(): Int = synchronized(pool) { pool.size.coerceAtLeast(offlineFallback.size) }

    suspend fun refreshRandomPool(pageCount: Int = 5): Int = withContext(Dispatchers.IO) {
        val fetched = Collections.synchronizedList(mutableListOf<AnimeCharacter>())
        val pages = buildSet {
            add(1)
            add(Random.nextInt(2, 6))
            while (size < pageCount.coerceIn(3, 6)) {
                add(Random.nextInt(2, 26))
            }
        }
        pages.map { pg -> async {
            val query = """
                {"query":"query { Page(page: $pg, perPage: 45) { characters(sort: FAVOURITES_DESC) { id name { full } favourites image { large } media(perPage: 1, sort: POPULARITY_DESC) { nodes { title { romaji } } } } } }"}
            """.trimIndent()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://graphql.anilist.co").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 7000
                    readTimeout = 9000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "AnimeThrone/1.1")
                    outputStream.use { it.write(query.toByteArray(Charsets.UTF_8)) }
                }
                if (conn.responseCode in 200..299) {
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val chars = JSONObject(raw)
                        .optJSONObject("data")
                        ?.optJSONObject("Page")
                        ?.optJSONArray("characters")
                    if (chars != null) {
                        for (i in 0 until chars.length()) {
                            val o = chars.getJSONObject(i)
                            val id = o.optInt("id", i).toString()
                            val name = o.optJSONObject("name")?.optString("full", "").orEmpty().trim()
                            val favs = o.optInt("favourites", 0)
                            val img = o.optJSONObject("image")?.optString("large", "").orEmpty()
                            val mediaNodes = o.optJSONObject("media")?.optJSONArray("nodes")
                            val anime = if (mediaNodes != null && mediaNodes.length() > 0) {
                                mediaNodes.getJSONObject(0).optJSONObject("title")?.optString("romaji", "Anime") ?: "Anime"
                            } else "Anime"
                            if (name.isNotBlank()) {
                                val r = rarityFromFavs(favs)
                                fetched.add(AnimeCharacter("al_$id", name, anime, img, favs, r, powerFromFavs(favs)))
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { conn?.disconnect() }
            }
        } }.awaitAll()
        synchronized(pool) {
            if (fetched.isNotEmpty()) {
                val combined = (pool + fetched)
                    .distinctBy { it.id }
                    .distinctBy { it.name.trim().lowercase() }
                    .takeLast(600)
                pool.clear()
                pool.addAll(combined)
            } else if (pool.isEmpty()) {
                pool.addAll(offlineFallback)
            } else {
                Unit
            }
            pool.size
        }
    }

    suspend fun ensurePoolLoaded(pageCount: Int = 5): List<AnimeCharacter> {
        if (synchronized(pool) { pool.size < 80 }) {
            refreshRandomPool(pageCount)
        }
        return synchronized(pool) { if (pool.isEmpty()) offlineFallback else pool.toList() }
    }

    /** Draws strictly UNIQUE characters (no duplicate names or IDs in the same hand!) */
    fun drawChoices(
        excludeIds: Set<String>,
        count: Int = 4,
        ssrBoost: Boolean = false,
        poolMode: String = "الكل"
    ): List<AnimeCharacter> {
        val chosen = animePool
        if (chosen.isNotEmpty()) return chosen.filterNot { it.id in excludeIds }.shuffled().take(count)
        val raw = synchronized(pool) {
            if (pool.isEmpty()) offlineFallback else pool.toList()
        }.filterNot { it.id in excludeIds }
            .distinctBy { it.id }
            .distinctBy { it.name.trim().lowercase() }

        val filtered = when (poolMode) {
            "الأساطير فقط" -> raw.filter { it.rarity == Rarity.LEGENDARY || it.rarity == Rarity.EPIC }
            "مفاجئ" -> raw.filter { it.rarity == Rarity.RARE || it.rarity == Rarity.COMMON || it.rarity == Rarity.EPIC }
            else -> raw
        }
        val source = (if (filtered.size >= count) filtered else if (raw.size >= count) raw else offlineFallback)
            .distinctBy { it.name.trim().lowercase() }

        val picked = source.shuffled().take(count).toMutableList()
        if (ssrBoost && picked.isNotEmpty()) {
            val usedNames = picked.map { it.name.trim().lowercase() }.toSet()
            val candidateLeg = source.filter {
                it.rarity == Rarity.LEGENDARY && it.name.trim().lowercase() !in usedNames
            }.shuffled().firstOrNull()
            if (candidateLeg != null) {
                picked[0] = candidateLeg
            }
        }
        return picked.distinctBy { it.name.trim().lowercase() }.shuffled()
    }

    suspend fun loadBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        bitmapCache[url]?.let { return@withContext it }
        var conn: HttpURLConnection? = null
        return@withContext try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AnimeThrone/1.1")
            }
            if (conn.responseCode in 200..299) {
                val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) bitmapCache[url] = bmp
                bmp
            } else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
