package com.abdelhak.animethrone

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BgObsidian = Color(0xFF060910)
private val ChampagneGold = Color(0xFFD8B872)
private val SmokedSurface = Color(0xCC111622)
private val SapphireTeam = Color(0xFF3B82F6)
private val PlatinumTeam = Color(0xFFCBD5E1)
private val RubyTeam = Color(0xFFE14B5A)
private val EmeraldWin = Color(0xFF10D98D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = ChampagneGold,
                        background = BgObsidian,
                        surface = SmokedSurface
                    )
                ) {
                    AnimeThroneApp()
                }
            }
        }
    }
}

@Composable
private fun AnimeThroneApp() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var settings by remember { mutableStateOf(GameStore.load(ctx)) }
    var loadingPool by remember { mutableStateOf(true) }
    var showOwnerRoom by remember { mutableStateOf(false) }
    var showNamesDialog by remember { mutableStateOf(false) }
    var showChatDialog by remember { mutableStateOf(false) }

    var p1Team by remember { mutableStateOf<List<AnimeCharacter>>(emptyList()) }
    var audTeam by remember { mutableStateOf<List<AnimeCharacter>>(emptyList()) }
    var p2Team by remember { mutableStateOf<List<AnimeCharacter>>(emptyList()) }
    var deck by remember { mutableStateOf<List<AnimeCharacter>>(emptyList()) }
    var revealedIdx by remember { mutableStateOf(-1) }
    var turn by remember { mutableStateOf(TeamSide.PLAYER_1) }
    var busyPick by remember { mutableStateOf(false) }
    var rivalLine by remember { mutableStateOf("اختر بطاقتك الأولى... إن كنت تجرؤ على تحدّي عرش الأنمي!") }
    var chatHistory by remember { mutableStateOf<List<RivalChatMsg>>(emptyList()) }
    var verdict by remember { mutableStateOf<BattleVerdict?>(null) }
    var judging by remember { mutableStateOf(false) }
    var poolCount by remember { mutableStateOf(AniListRepository.poolSize()) }
    var twistUsed by remember { mutableStateOf(false) }
    var serverConfig by remember { mutableStateOf(AnimeServerConfig()) }
    var showAnimeDialog by remember { mutableStateOf(true) }
    var animeLabel by remember { mutableStateOf("عشوائي") }
    var loadingAnime by remember { mutableStateOf(false) }
    var matchId by remember { mutableStateOf(0) }
    var rewarded by remember { mutableStateOf(false) }

    fun usedIds(): Set<String> = (p1Team + audTeam + p2Team).map { it.id }.toSet()

    fun saveSettings(updated: GameSettings) {
        settings = updated
        GameStore.save(ctx, updated)
    }

    fun nextTurn(cur: TeamSide): TeamSide = when (cur) {
        TeamSide.PLAYER_1 -> if (settings.audienceEnabled) TeamSide.AUDIENCE else TeamSide.PLAYER_2
        TeamSide.AUDIENCE -> TeamSide.PLAYER_2
        TeamSide.PLAYER_2 -> TeamSide.PLAYER_1
    }

    fun isDraftComplete(): Boolean {
        val target = settings.slotsPerTeam
        val audOk = !settings.audienceEnabled || audTeam.size >= target
        return p1Team.size >= target && p2Team.size >= target && audOk
    }

    fun dealNewDeck() {
        revealedIdx = -1
        deck = AniListRepository.drawChoices(usedIds(), count = 4, ssrBoost = settings.ssrBoost, poolMode = settings.poolMode)
        deck.forEach { c -> scope.launch { AniListRepository.loadBitmap(c.imageUrl) } }
    }

    fun resetMatch() {
        matchId++
        rewarded = false
        p1Team = emptyList()
        audTeam = emptyList()
        p2Team = emptyList()
        turn = TeamSide.PLAYER_1
        verdict = null
        busyPick = false
        judging = false
        twistUsed = false
        revealedIdx = -1
        rivalLine = "جولة جديدة! اختر بطاقتك الأولى وأرِني قوتك."
        dealNewDeck()
    }

    fun triggerBattleJudgment() {
        if (judging) return
        judging = true
        val id = matchId
        rivalLine = "جاري تحليل المعركة وإعلان الفائز..."
        scope.launch {
            val v = GeminiRivalEngine.judgeBattle(settings, p1Team, p2Team, audTeam)
            if (id != matchId) return@launch
            verdict = v
            judging = false
            val won = v.winnerLabel == settings.p1Name
            if (rewarded) return@launch
            rewarded = true
            val updatedSet = settings.copy(
                matchesPlayed = settings.matchesPlayed + 1,
                wins = settings.wins + if (won) 1 else 0,
                gems = settings.gems + if (won) 40 else 15
            )
            saveSettings(updatedSet)
            GameStore.appendMatchHistory(ctx, "${v.winnerLabel} فاز (${v.p1Percent}% مقابل ${v.p2Percent}%) · MVP: ${v.mvpName}")
            if (updatedSet.firebaseProjectId.isNotBlank()) {
                AnimeCloudBridge.pingPresence(
                    updatedSet.firebaseProjectId,
                    GameStore.getDeviceId(ctx),
                    updatedSet.p1Name,
                    updatedSet.wins,
                    updatedSet.matchesPlayed
                )
            }
            rivalLine = "انتهت المعركة! الفائز هو ${v.winnerLabel} (${if (won) "+40💎" else "+15💎"})."
        }
    }

    fun pickCard(index: Int, autoAi: Boolean = false) {
        if ((busyPick && !autoAi) || isDraftComplete() || index !in deck.indices) return
        busyPick = true
        val chosen = deck[index]
        revealedIdx = index
        val id = matchId
        scope.launch {
            delay(300L)
            if (id != matchId) return@launch
            when (turn) {
                TeamSide.PLAYER_1 -> p1Team = p1Team + chosen
                TeamSide.AUDIENCE -> audTeam = audTeam + chosen
                TeamSide.PLAYER_2 -> p2Team = p2Team + chosen
            }

            if (settings.vsAi) {
                val mine = turn == TeamSide.PLAYER_1
                scope.launch {
                    val reaction = GeminiRivalEngine.rivalReaction(settings, chosen, mine)
                    if (id != matchId) return@launch
                    if (!judging && verdict == null) rivalLine = reaction
                    chatHistory = (chatHistory + RivalChatMsg(settings.p2Name, reaction, true)).takeLast(14)
                }
            }

            if (isDraftComplete()) {
                revealedIdx = -1
                busyPick = false
                triggerBattleJudgment()
                return@launch
            }

            // Advance turn skipping full teams
            var nt = nextTurn(turn)
            var guard = 0
            while (guard < 4) {
                val full = when (nt) {
                    TeamSide.PLAYER_1 -> p1Team.size >= settings.slotsPerTeam
                    TeamSide.AUDIENCE -> !settings.audienceEnabled || audTeam.size >= settings.slotsPerTeam
                    TeamSide.PLAYER_2 -> p2Team.size >= settings.slotsPerTeam
                }
                if (!full) break
                nt = nextTurn(nt)
                guard++
            }
            turn = nt
            dealNewDeck()
            busyPick = settings.vsAi && turn == TeamSide.PLAYER_2

            // If AI turn, let Gemini Rival automatically draft!
            if (settings.vsAi && turn == TeamSide.PLAYER_2 && !isDraftComplete()) {
                delay(350L)
                if (id != matchId) return@launch
                val smart = settings.difficulty == 2 || (settings.difficulty == 1 && Math.random() < 0.5)
                val bestIdx = (if (smart) deck.indices.maxByOrNull { deck[it].power } else deck.indices.randomOrNull()) ?: 0
                pickCard(bestIdx, autoAi = true)
            }
        }
    }

    LaunchedEffect(Unit) {
        AniListRepository.ensurePoolLoaded(pageCount = 5)
        poolCount = AniListRepository.poolSize()
        loadingPool = false
        dealNewDeck()
        if (settings.firebaseProjectId.isNotBlank()) {
            AnimeCloudBridge.pingPresence(
                settings.firebaseProjectId,
                GameStore.getDeviceId(ctx),
                settings.p1Name,
                settings.wins,
                settings.matchesPlayed
            )
            serverConfig = AnimeCloudBridge.fetchConfig(settings.firebaseProjectId)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(BgObsidian)) {
        // Luxury dark anime multiverse ensemble background
        Image(
            painter = painterResource(R.drawable.anime_arena_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.55f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xD9060910), Color(0x8A060910), Color(0xE8060910))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Luxury Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SmokedSurface)
                    .border(0.9.dp, ChampagneGold.copy(0.45f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher),
                        contentDescription = "عرش الأنمي",
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).border(1.dp, ChampagneGold, RoundedCornerShape(9.dp))
                    )
                    Column {
                        Text("عرش الأنمي", color = ChampagneGold, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        Text("فوز: ${settings.wins}/${settings.matchesPlayed}", color = Color(0xFF9CA3AF), fontSize = 9.5.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(ChampagneGold.copy(0.14f))
                            .border(0.8.dp, ChampagneGold.copy(0.6f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text("💎 ${settings.gems}", color = ChampagneGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    IconButton(onClick = { showNamesDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, "أسماء اللاعبين", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(ChampagneGold.copy(0.18f))
                            .border(1.dp, ChampagneGold, CircleShape)
                            .clickable { showOwnerRoom = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, "غرفة المالك", tint = ChampagneGold, modifier = Modifier.size(17.dp))
                    }
                }
            }

            if (serverConfig.announcement.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ChampagneGold.copy(0.18f))
                        .border(0.8.dp, ChampagneGold.copy(0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("📢 ${serverConfig.announcement}", color = ChampagneGold, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Turn Status + Reroll Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (turnLabel, turnColor) = when (turn) {
                    TeamSide.PLAYER_1 -> "دور: ${settings.p1Name}" to SapphireTeam
                    TeamSide.AUDIENCE -> "دور: ${settings.audienceName}" to PlatinumTeam
                    TeamSide.PLAYER_2 -> "دور: ${settings.p2Name}" to RubyTeam
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(turnColor.copy(0.18f))
                        .border(0.9.dp, turnColor.copy(0.75f), RoundedCornerShape(99.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(if (loadingPool) "جاري تحميل الشخصيات..." else turnLabel, color = turnColor, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (!busyPick && !twistUsed && p1Team.isNotEmpty() && p2Team.isNotEmpty() && !isDraftComplete()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(RubyTeam.copy(0.2f))
                                .border(0.8.dp, RubyTeam.copy(0.75f), RoundedCornerShape(99.dp))
                                .clickable {
                                    val myWeakIdx = p1Team.indices.minByOrNull { p1Team[it].power } ?: return@clickable
                                    val theirBestIdx = p2Team.indices.maxByOrNull { p2Team[it].power } ?: return@clickable
                                    val myWeak = p1Team[myWeakIdx]
                                    val theirBest = p2Team[theirBestIdx]
                                    p1Team = p1Team.toMutableList().apply { set(myWeakIdx, theirBest) }
                                    p2Team = p2Team.toMutableList().apply { set(theirBestIdx, myWeak) }
                                    twistUsed = true
                                    rivalLine = "يا غشّاش! بدّلت ${theirBest.name} مع ${myWeak.name}!"
                                    Toast.makeText(ctx, "🔁 تم التبديل: أخذت ${theirBest.name}!", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) { Text("🔁 تبديل", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold) }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(SmokedSurface)
                            .border(0.8.dp, ChampagneGold.copy(0.5f), RoundedCornerShape(99.dp))
                            .clickable(enabled = !busyPick && !isDraftComplete()) {
                                if (settings.unlimitedRerolls || settings.gems >= 25) {
                                    if (!settings.unlimitedRerolls) saveSettings(settings.copy(gems = settings.gems - 25))
                                    dealNewDeck()
                                } else {
                                    Toast.makeText(ctx, "تحتاج 25 جوهرة لإعادة السحب!", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            if (settings.unlimitedRerolls) "🔄 إعادة (مجاني)" else "🔄 إعادة (25💎)",
                            color = ChampagneGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SmokedSurface)
                            .border(0.8.dp, Color.White.copy(0.22f), CircleShape)
                            .clickable { resetMatch() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, "إعادة المباراة", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }

            OutlinedButton(onClick = { showAnimeDialog = true }, modifier = Modifier.fillMaxWidth().height(36.dp)) {
                Text(if (loadingAnime) "جاري تحميل الأنمي..." else "🎴 الأنمي: $animeLabel · تغيير", color = ChampagneGold, fontSize = 11.sp)
            }

            // 4 Luxury Mystery Cards Row
            Row(
                modifier = Modifier.fillMaxWidth().height(152.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val strongestPower = remember(deck) { deck.maxOfOrNull { it.power } ?: -1 }
                for (i in 0 until 4) {
                    val ch = deck.getOrNull(i)
                    val isRevealed = (i == revealedIdx) && ch != null
                    val isBest = settings.xrayPeek && ch != null && ch.power == strongestPower && strongestPower > 0
                    val scaleX by animateFloatAsState(
                        targetValue = if (isRevealed) 1.04f else 1f,
                        animationSpec = tween(260),
                        label = "card_scale"
                    )
                    val rim = if (i % 2 == 0) RubyTeam else SapphireTeam
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer { this.scaleX = scaleX; this.scaleY = scaleX }
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0A0D14))
                            .border(if (isBest) 2.2.dp else 1.1.dp, if (isRevealed || isBest) ChampagneGold else rim.copy(0.75f), RoundedCornerShape(14.dp))
                            .clickable(enabled = ch != null && !loadingAnime && !busyPick && !isDraftComplete()) { pickCard(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRevealed && ch != null) {
                            CharacterCardContent(ch, showPower = true)
                        } else {
                            Image(
                                painter = painterResource(R.drawable.anime_card_back),
                                contentDescription = "بطاقة غامضة",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (settings.xrayPeek && ch != null) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Color.Black.copy(0.78f))
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("${if (isBest) "👑 " else "👁 "}${ch.name}", color = if (isBest) Color(0xFFFFE082) else ChampagneGold, fontSize = 8.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${ch.rarity.label} · ${ch.power}", color = EmeraldWin, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Smoked-Glass AI Rival Waveform Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SmokedSurface)
                    .border(0.9.dp, ChampagneGold.copy(0.45f), RoundedCornerShape(14.dp))
                    .clickable { showChatDialog = true }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ChampagneGold.copy(0.16f))
                        .border(0.8.dp, ChampagneGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎙", fontSize = 14.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(settings.p2Name, color = ChampagneGold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    Text(rivalLine, color = Color.White, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text("رد 💬", color = SapphireTeam, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            // 3 Prestigious Smoked-Glass Team Panels (Sapphire · Optional Platinum Audience · Deep Ruby)
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                TeamPanel(
                    title = settings.p1Name,
                    team = p1Team,
                    score = if (p1Team.isEmpty()) 0 else teamScore(p1Team, settings.captainBoost) + settings.ownerBonusPercent * 4,
                    maxSlots = settings.slotsPerTeam,
                    accent = SapphireTeam,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                if (settings.audienceEnabled) {
                    TeamPanel(
                        title = settings.audienceName,
                        team = audTeam,
                    score = if (audTeam.isEmpty()) 0 else teamScore(audTeam, settings.captainBoost),
                        maxSlots = settings.slotsPerTeam,
                        accent = PlatinumTeam,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                TeamPanel(
                    title = settings.p2Name,
                    team = p2Team,
                    score = if (p2Team.isEmpty()) 0 else teamScore(p2Team, settings.captainBoost),
                    maxSlots = settings.slotsPerTeam,
                    accent = RubyTeam,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Bottom Action Bar
            Button(
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDraftComplete()) ChampagneGold else Color(0xFF1F2633),
                    contentColor = if (isDraftComplete()) Color(0xFF14110B) else Color.White
                ),
                enabled = !loadingAnime,
                onClick = {
                    if (isDraftComplete()) triggerBattleJudgment()
                    else {
                        val rand = deck.indices.randomOrNull() ?: return@Button
                        pickCard(rand)
                    }
                }
            ) {
                Text(
                    when {
                        judging -> "جاري تقييم المعركة..."
                        isDraftComplete() -> "إعلان الفائز وتقييم Gemini ⚔️"
                        else -> "اسحب بطاقة عشوائية الآن ⚔️"
                    },
                    fontWeight = FontWeight.Black,
                    fontSize = 13.5.sp
                )
            }
        }
    }

    if (showAnimeDialog) {
        AnimePickerDialog(
            difficulty = settings.difficulty,
            onDifficulty = { saveSettings(settings.copy(difficulty = it)) },
            onPick = { label, query ->
                showAnimeDialog = false
                loadingAnime = true
                matchId++
                busyPick = false
                scope.launch {
                    val n = if (query == null) { AniListRepository.useRandom(); -1 } else AniListRepository.useAnime(query)
                    loadingAnime = false
                    if (n == 0) Toast.makeText(ctx, "تعذّر تحميل هذا الأنمي، تأكد من الاسم والإنترنت", Toast.LENGTH_LONG).show()
                    else {
                        animeLabel = label
                        if (n in 1..20) saveSettings(settings.copy(slotsPerTeam = 3))
                    }
                    resetMatch()
                }
            },
            onDismiss = { showAnimeDialog = false }
        )
    }

    if (showOwnerRoom) {
        OwnerRoomDialog(
            current = settings,
            poolCount = poolCount,
            onRefreshPool = {
                val n = AniListRepository.refreshRandomPool(pageCount = 5)
                poolCount = n
                dealNewDeck()
                n
            },
            onUpdate = { updated ->
                val resetNeeded = updated.slotsPerTeam != settings.slotsPerTeam || updated.audienceEnabled != settings.audienceEnabled
                saveSettings(updated)
                if (resetNeeded) resetMatch() else dealNewDeck()
            },
            onServerConfigChanged = { serverConfig = it },
            onResetMatchHistory = {
                saveSettings(settings.copy(wins = 0, matchesPlayed = 0))
                GameStore.clearMatchHistory(ctx)
                Toast.makeText(ctx, "تم تصفير سجل المباريات ✅", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showOwnerRoom = false }
        )
    }

    if (showNamesDialog) {
        PlayerNamesDialog(
            settings = settings,
            onSave = { p1, p2, aud ->
                saveSettings(settings.copy(p1Name = p1, p2Name = p2, audienceName = aud))
                showNamesDialog = false
            },
            onDismiss = { showNamesDialog = false }
        )
    }

    if (showChatDialog) {
        RivalChatDialog(
            settings = settings,
            history = chatHistory,
            onSend = { msg ->
                chatHistory = (chatHistory + RivalChatMsg(settings.p1Name, msg, false)).takeLast(14)
                scope.launch {
                    val reply = GeminiRivalEngine.replyToPlayer(settings, msg)
                    rivalLine = reply
                    chatHistory = (chatHistory + RivalChatMsg(settings.p2Name, reply, true)).takeLast(14)
                }
            },
            onDismiss = { showChatDialog = false }
        )
    }

    verdict?.let { v ->
        BattleVerdictDialog(
            settings = settings,
            verdict = v,
            onShare = {
                val txt = "⚔️ نتيجة معركة عرش الأنمي ⚔️\nالفائز: ${v.winnerLabel}\n${settings.p1Name}: ${v.p1Percent}% · ${settings.p2Name}: ${v.p2Percent}%\nنجم المباراة (MVP): ${v.mvpName}\n${v.summary}"
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, txt)
                }
                ctx.startActivity(Intent.createChooser(intent, "مشاركة نتيجة المعركة"))
            },
            onRematch = { resetMatch() },
            onDismiss = { verdict = null }
        )
    }
}

@Composable
private fun TeamPanel(
    title: String,
    team: List<AnimeCharacter>,
    maxSlots: Int,
    accent: Color,
    score: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SmokedSurface)
            .border(1.dp, accent.copy(0.65f), RoundedCornerShape(16.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(0.22f))
                .padding(vertical = 4.dp, horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(title, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val rows = if (maxSlots == 3) 3 else 3
        val cols = if (maxSlots == 3) 1 else 2
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until cols) {
                        val idx = r * cols + c
                        val ch = team.getOrNull(idx)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0A0E16))
                                .border(0.8.dp, if (ch != null) Color(ch.rarity.colorHex) else Color.White.copy(0.14f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (ch != null) {
                                CharacterCardContent(ch, showPower = false)
                            } else {
                                Text("+", color = Color.White.copy(0.18f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        Text(
            "⚡ $score",
            color = accent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CharacterCardContent(ch: AnimeCharacter, showPower: Boolean) {
    var bmp by remember(ch.imageUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(ch.imageUrl) {
        if (ch.imageUrl.isNotBlank()) bmp = AniListRepository.loadBitmap(ch.imageUrl)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        val loaded = bmp
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = ch.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(ch.rarity.colorHex).copy(0.38f), Color(0xFF0B0F18)))),
                contentAlignment = Alignment.Center
            ) {
                Text(ch.name.take(2).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.88f))))
                .padding(horizontal = 3.dp, vertical = 2.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(ch.name, color = Color.White, fontSize = if (showPower) 9.sp else 7.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (showPower) {
                    Text("${ch.rarity.label} · ${ch.power}", color = Color(ch.rarity.colorHex), fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun PlayerNamesDialog(
    settings: GameSettings,
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var p1 by remember { mutableStateOf(settings.p1Name) }
    var p2 by remember { mutableStateOf(settings.p2Name) }
    var aud by remember { mutableStateOf(settings.audienceName) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0D111A))
                .border(1.dp, ChampagneGold, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("✏️ أسماء المشاركين في التحدي", color = ChampagneGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            OutlinedTextField(value = p1, onValueChange = { p1 = it }, label = { Text("اسمك (الفريق الأزرق)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = p2, onValueChange = { p2 = it }, label = { Text("اسم الخصم (الفريق الأحمر)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = aud, onValueChange = { aud = it }, label = { Text("اسم الفريق الثالث") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("إلغاء", color = Color.White) }
                Button(
                    onClick = { onSave(p1.trim().ifBlank { "اللاعب 1" }, p2.trim().ifBlank { "الخصم" }, aud.trim().ifBlank { "الجمهور" }) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = Color(0xFF14110B))
                ) { Text("حفظ", fontWeight = FontWeight.Black) }
            }
        }
    }
}

@Composable
private fun RivalChatDialog(
    settings: GameSettings,
    history: List<RivalChatMsg>,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0D111A))
                .border(1.dp, ChampagneGold.copy(0.75f), RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("💬 تحدَّ ${settings.p2Name}", color = ChampagneGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "إغلاق", tint = Color.White) }
            }
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 280.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                history.forEach { m ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (m.isAi) RubyTeam.copy(0.16f) else SapphireTeam.copy(0.16f))
                            .padding(8.dp)
                    ) {
                        Column {
                            Text(m.sender, color = if (m.isAi) ChampagneGold else SapphireTeam, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Text(m.text, color = Color.White, fontSize = 11.5.sp)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("اكتب رسالة للخصم...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = Color(0xFF14110B)),
                    onClick = {
                        val txt = input.trim()
                        if (txt.isNotBlank()) {
                            onSend(txt)
                            input = ""
                        }
                    }
                ) { Text("إرسال", fontWeight = FontWeight.Black) }
            }
        }
    }
}

@Composable
private fun BattleVerdictDialog(
    settings: GameSettings,
    verdict: BattleVerdict,
    onShare: () -> Unit,
    onRematch: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .windowInsetsPadding(WindowInsets.systemBars)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0C1018))
                .border(1.4.dp, ChampagneGold, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🏆 نتيجة المعركة", color = ChampagneGold, fontWeight = FontWeight.Black, fontSize = 18.sp)
            Text("الفائز: ${verdict.winnerLabel}", color = EmeraldWin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ScoreChip(settings.p1Name, "${verdict.p1Percent}%", SapphireTeam, Modifier.weight(1f))
                if (settings.audienceEnabled && verdict.audPercent > 0) {
                    ScoreChip(settings.audienceName, "${verdict.audPercent}%", PlatinumTeam, Modifier.weight(1f))
                }
                ScoreChip(settings.p2Name, "${verdict.p2Percent}%", RubyTeam, Modifier.weight(1f))
            }
            Text("⭐ نجم المباراة (MVP): ${verdict.mvpName}", color = ChampagneGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(verdict.summary, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Share, "مشاركة", tint = ChampagneGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مشاركة", color = ChampagneGold, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onRematch,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = Color(0xFF14110B))
                ) { Text("جولة جديدة", fontWeight = FontWeight.Black) }
            }
        }
    }
}

@Composable
private fun ScoreChip(label: String, pct: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(0.16f))
            .border(0.8.dp, color.copy(0.65f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = Color.White, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(pct, color = color, fontSize = 15.sp, fontWeight = FontWeight.Black)
    }
}
