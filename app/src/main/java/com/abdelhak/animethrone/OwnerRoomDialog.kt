package com.abdelhak.animethrone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

private val GoldChampagne = Color(0xFFD8B872)
private val ObsidianPanel = Color(0xFF0C0F16)
private val SmokedGlass = Color(0xFF151A24)
private val EmeraldOk = Color(0xFF10D98D)
private val RubyAlert = Color(0xFFE14B5A)
private val SapphireInfo = Color(0xFF4D9DE0)

@Composable
fun OwnerRoomDialog(
    current: GameSettings,
    poolCount: Int,
    onRefreshPool: suspend () -> Int,
    onUpdate: (GameSettings) -> Unit,
    onServerConfigChanged: (AnimeServerConfig) -> Unit,
    onResetMatchHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    var unlocked by remember { mutableStateOf(false) }
    var passInput by remember { mutableStateOf("") }
    var passErr by remember { mutableStateOf("") }
    var draft by remember(current) { mutableStateOf(current) }
    var testStatus by remember { mutableStateOf("") }
    var testOk by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var poolStatus by remember { mutableStateOf("القائمة الحالية: $poolCount شخصية") }
    var refreshingPool by remember { mutableStateOf(false) }

    var dashboard by remember { mutableStateOf<ServerDashboard?>(null) }
    var serverMsg by remember { mutableStateOf("") }
    var serverBusy by remember { mutableStateOf(false) }
    var announceIn by remember { mutableStateOf("") }
    var maintIn by remember { mutableStateOf(false) }
    val history = remember(unlocked) { GameStore.getMatchHistory(ctx) }

    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding()
                .clip(RoundedCornerShape(22.dp))
                .background(ObsidianPanel)
                .border(1.2.dp, GoldChampagne.copy(0.65f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("👑 غرفة المالك", color = GoldChampagne, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text("الجواهر · الأقوى في السحب · عالم الأنمي · Gemini · السيرفر", color = Color(0xFF9CA3AF), fontSize = 10.sp)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "إغلاق", tint = Color.White)
                }
            }

            if (!unlocked) {
                OutlinedTextField(
                    value = passInput,
                    onValueChange = { passInput = it; passErr = "" },
                    label = { Text("كلمة سر المالك", fontSize = 12.sp) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldChampagne,
                        unfocusedBorderColor = Color.White.copy(0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                if (passErr.isNotBlank()) {
                    Text(passErr, color = RubyAlert, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldChampagne, contentColor = Color(0xFF14110B)),
                    onClick = {
                        if (passInput.trim() == GameStore.OWNER_PASSWORD) {
                            unlocked = true
                        } else {
                            passErr = "كلمة السر غير صحيحة!"
                        }
                    }
                ) {
                    Text("دخول غرفة المالك", fontWeight = FontWeight.Black, fontSize = 13.5.sp)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1) Gems Manager
                    SectionCard("💎 إدارة الجواهر (الرصيد: ${draft.gems})") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("+100" to 100, "+500" to 500, "+2000" to 2000).forEach { (lbl, amt) ->
                                SmallPill(lbl, GoldChampagne, Modifier.weight(1f)) {
                                    draft = draft.copy(gems = draft.gems + amt)
                                }
                            }
                            SmallPill("تصفير", RubyAlert, Modifier.weight(1f)) {
                                draft = draft.copy(gems = 0)
                            }
                        }
                    }

                    // 2) Owner Perks / Cheats
                    SectionCard("👁 مزايا وصلاحيات المالك") {
                        OwnerToggleRow("كشف البطاقات + تمييز 👑 الأقوى", draft.xrayPeek) { draft = draft.copy(xrayPeek = it) }
                        OwnerToggleRow("إعادة سحب مجانية غير محدودة", draft.unlimitedRerolls) { draft = draft.copy(unlimitedRerolls = it) }
                        OwnerToggleRow("ضمان بطاقة أسطورية (SSR)", draft.ssrBoost) { draft = draft.copy(ssrBoost = it) }
                        OwnerToggleRow("مضاعفة قوة قائد الفريق (×1.5)", draft.captainBoost) { draft = draft.copy(captainBoost = it) }
                        Text("بونص قوة لفريق المالك: +${draft.ownerBonusPercent}%", color = GoldChampagne, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(0, 10, 20, 35).forEach { b ->
                                SmallPill(if (b == 0) "متوازن" else "+$b%", if (draft.ownerBonusPercent == b) EmeraldOk else Color.White.copy(0.45f), Modifier.weight(1f)) {
                                    draft = draft.copy(ownerBonusPercent = b)
                                }
                            }
                        }
                    }

                    // 3) Anime Universe Pool Controls
                    SectionCard("🌍 عالم الأنمي المتجدد") {
                        Text(poolStatus, color = Color(0xFFD1D5DB), fontSize = 10.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("الكل", "الأساطير فقط", "مفاجئ").forEach { mode ->
                                SmallPill(mode, if (draft.poolMode == mode) SapphireInfo else Color.White.copy(0.4f), Modifier.weight(1f)) {
                                    draft = draft.copy(poolMode = mode)
                                }
                            }
                        }
                        OutlinedButton(
                            enabled = !refreshingPool,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                refreshingPool = true
                                poolStatus = "جاري جلب دفعة جديدة من كل عالم الأنمي..."
                                scope.launch {
                                    val total = onRefreshPool()
                                    poolStatus = "تم تحديث القائمة: $total شخصية فريدة ✅"
                                    refreshingPool = false
                                }
                            }
                        ) {
                            Text(if (refreshingPool) "جاري التحديث..." else "🔄 تجديد وجلب شخصيات جديدة", color = GoldChampagne, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // 4) Match Controls
                    SectionCard("🎮 إعدادات المباراة") {
                        OwnerToggleRow("تفعيل فريق «الجمهور» (3 فرق)", draft.audienceEnabled) { draft = draft.copy(audienceEnabled = it) }
                        OwnerToggleRow("ضد الذكاء الاصطناعي Gemini", draft.vsAi) { draft = draft.copy(vsAi = it) }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            SmallPill("3 خانات (سريعة)", if (draft.slotsPerTeam == 3) SapphireInfo else Color.White.copy(0.4f), Modifier.weight(1f)) {
                                draft = draft.copy(slotsPerTeam = 3)
                            }
                            SmallPill("6 خانات (كاملة)", if (draft.slotsPerTeam == 6) SapphireInfo else Color.White.copy(0.4f), Modifier.weight(1f)) {
                                draft = draft.copy(slotsPerTeam = 6)
                            }
                        }
                        Text("أسلوب الخصم الذكي:", color = Color(0xFFD1D5DB), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("مغرور", "مضحك", "جاد").forEach { style ->
                                SmallPill(style, if (draft.aiPersonality == style) GoldChampagne else Color.White.copy(0.4f), Modifier.weight(1f)) {
                                    draft = draft.copy(aiPersonality = style)
                                }
                            }
                        }
                    }

                    // 5) Upgraded Gemini AI Settings
                    SectionCard("🤖 ذكاء Gemini (أحدث النماذج)") {
                        OutlinedTextField(
                            value = draft.geminiApiKey,
                            onValueChange = { draft = draft.copy(geminiApiKey = it) },
                            label = { Text("مفتاح Gemini API (AIza...)", fontSize = 11.sp) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GoldChampagne,
                                unfocusedBorderColor = Color.White.copy(0.18f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                            GeminiRivalEngine.SUPPORTED_MODELS.forEach { mdl ->
                                val short = mdl.removePrefix("gemini-")
                                SmallPill(short, if (draft.geminiModel == mdl) EmeraldOk else Color.White.copy(0.4f), Modifier.weight(1f)) {
                                    draft = draft.copy(geminiModel = mdl)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                enabled = !testing,
                                onClick = {
                                    testing = true
                                    testStatus = "جاري اختبار الاتصال..."
                                    scope.launch {
                                        val res = GeminiRivalEngine.callGemini(draft.geminiApiKey, draft.geminiModel, "قل فقط: جاهز للمعركة!")
                                        testOk = res.isSuccess
                                        testStatus = if (res.isSuccess) "متصل ✅ ${res.getOrNull()?.take(24)}" else "❌ ${res.exceptionOrNull()?.message ?: "خطأ"}"
                                        testing = false
                                    }
                                }
                            ) {
                                Text(if (testing) "فحص..." else "اختبار Gemini", color = SapphireInfo, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                            if (testStatus.isNotBlank()) {
                                Text(testStatus, color = if (testOk) EmeraldOk else RubyAlert, fontSize = 9.5.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    // 6) Firebase Public Server & Live Players
                    SectionCard("🌐 سيرفر اللاعبين المباشر (Firebase)") {
                        OutlinedTextField(
                            value = draft.firebaseProjectId,
                            onValueChange = { draft = draft.copy(firebaseProjectId = it) },
                            label = { Text("معرّف مشروع Firebase (Project ID)", fontSize = 10.5.sp) },
                            placeholder = { Text("مثال: anime-throne-dz", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SapphireInfo,
                                unfocusedBorderColor = Color.White.copy(0.18f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                enabled = !serverBusy,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val pid = draft.firebaseProjectId.trim()
                                    if (pid.isBlank()) {
                                        serverMsg = "أدخل Project ID من Firebase أولاً"
                                        return@OutlinedButton
                                    }
                                    serverBusy = true
                                    serverMsg = "جاري جلب المتصلين..."
                                    scope.launch {
                                        val d = AnimeCloudBridge.fetchDashboard(pid)
                                        dashboard = d
                                        if (d != null) {
                                            announceIn = d.config.announcement
                                            maintIn = d.config.maintenance
                                            onServerConfigChanged(d.config)
                                            serverMsg = "متصل ✅ إجمالي اللاعبين: ${d.totalPlayers} · متصل الآن: ${d.onlinePlayers.size}"
                                        } else {
                                            serverMsg = "تعذّر الوصول — تأكد من Project ID وقواعد Firestore"
                                        }
                                        serverBusy = false
                                    }
                                }
                            ) {
                                Text(if (serverBusy) "جاري الجلب..." else "تحديث المتصلين", color = SapphireInfo, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (serverMsg.isNotBlank()) {
                            Text(serverMsg, color = if (dashboard != null) EmeraldOk else RubyAlert, fontSize = 10.sp)
                        }
                        dashboard?.let { d ->
                            if (d.onlinePlayers.isNotEmpty()) {
                                Text("🟢 المتصلون الآن (آخر 5 دقائق):", color = EmeraldOk, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                d.onlinePlayers.take(8).forEach { pl ->
                                    Text("• ${pl.name} · ${pl.model} · فوز ${pl.wins}/${pl.matches}", color = Color.White, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (d.leaderboard.isNotEmpty()) {
                                Text("🏆 المتصدرون:", color = GoldChampagne, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                d.leaderboard.take(5).forEachIndexed { idx, pl ->
                                    Text("${idx + 1}. ${pl.name} — ${pl.wins} فوز", color = Color(0xFFD1D5DB), fontSize = 9.5.sp)
                                }
                            }
                            OutlinedTextField(
                                value = announceIn,
                                onValueChange = { announceIn = it },
                                label = { Text("📢 إعلان عام لكل الهواتف", fontSize = 10.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OwnerToggleRow("وضع الصيانة المؤقت للجميع", maintIn) { maintIn = it }
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF041A12)),
                                onClick = {
                                    scope.launch {
                                        val ok = AnimeCloudBridge.pushConfig(draft.firebaseProjectId, announceIn, maintIn)
                                        if (ok) {
                                            onServerConfigChanged(AnimeServerConfig(announceIn, maintIn))
                                            serverMsg = "تم نشر الإعلان والإعدادات للجميع ✅"
                                        } else {
                                            serverMsg = "تعذّر النشر — تحقق من صلاحيات Firestore"
                                        }
                                    }
                                }
                            ) { Text("نشر الإعلان لجميع اللاعبين", fontWeight = FontWeight.Black, fontSize = 11.sp) }
                        }
                    }

                    // 7) Last 10 Matches History
                    if (history.isNotEmpty()) {
                        SectionCard("📜 آخر المعارك (${history.size})") {
                            history.take(10).forEach { entry ->
                                Text("• $entry", color = Color(0xFFD1D5DB), fontSize = 9.8.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onResetMatchHistory
                    ) {
                        Text("إعادة تعيين سجل الفوز والمباريات", color = RubyAlert, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldChampagne, contentColor = Color(0xFF14110B)),
                    onClick = {
                        onUpdate(draft)
                        onDismiss()
                    }
                ) {
                    Text("حفظ وتطبيق جميع التغييرات ✅", fontWeight = FontWeight.Black, fontSize = 13.5.sp)
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SmokedGlass)
            .border(0.8.dp, Color.White.copy(0.12f), RoundedCornerShape(14.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(title, color = GoldChampagne, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        content()
    }
}

@Composable
private fun OwnerToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SmallPill(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(0.16f))
            .border(0.8.dp, color.copy(0.65f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 7.dp, horizontal = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
