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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    onUpdate: (GameSettings) -> Unit,
    onResetMatchHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var unlocked by remember { mutableStateOf(false) }
    var passInput by remember { mutableStateOf("") }
    var passErr by remember { mutableStateOf("") }
    var draft by remember(current) { mutableStateOf(current) }
    var testStatus by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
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
                    Text("تحكم كامل في اللعبة · الجواهر · كشف البطاقات · Gemini", color = Color(0xFF9CA3AF), fontSize = 10.5.sp)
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
                        OwnerToggleRow("كشف البطاقات المقلوبة (X-Ray)", draft.xrayPeek) { draft = draft.copy(xrayPeek = it) }
                        OwnerToggleRow("إعادة سحب مجانية غير محدودة", draft.unlimitedRerolls) { draft = draft.copy(unlimitedRerolls = it) }
                        OwnerToggleRow("ضمان بطاقة أسطورية (SSR)", draft.ssrBoost) { draft = draft.copy(ssrBoost = it) }
                        Text("بونص قوة لفريق المالك: +${draft.ownerBonusPercent}%", color = GoldChampagne, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(0, 10, 20, 35).forEach { b ->
                                SmallPill(if (b == 0) "متوازن" else "+$b%", if (draft.ownerBonusPercent == b) EmeraldOk else Color.White.copy(0.45f), Modifier.weight(1f)) {
                                    draft = draft.copy(ownerBonusPercent = b)
                                }
                            }
                        }
                    }

                    // 3) Match Controls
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

                    // 4) Gemini AI Settings
                    SectionCard("🤖 إعدادات ذكاء Gemini") {
                        OutlinedTextField(
                            value = draft.geminiApiKey,
                            onValueChange = { draft = draft.copy(geminiApiKey = it) },
                            label = { Text("مفتاح Gemini API", fontSize = 11.sp) },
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("gemini-2.5-flash", "gemini-2.0-flash").forEach { mdl ->
                                SmallPill(mdl, if (draft.geminiModel == mdl) EmeraldOk else Color.White.copy(0.4f), Modifier.weight(1f)) {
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
                                        testStatus = if (res.isSuccess) "متصل بنجاح ✅ ${res.getOrNull()}" else "تعذّر الاتصال ❌"
                                        testing = false
                                    }
                                }
                            ) {
                                Text(if (testing) "جاري الفحص..." else "اختبار Gemini", color = SapphireInfo, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            if (testStatus.isNotBlank()) {
                                Text(testStatus, color = EmeraldOk, fontSize = 10.sp, modifier = Modifier.weight(1f))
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
            .padding(vertical = 7.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}
