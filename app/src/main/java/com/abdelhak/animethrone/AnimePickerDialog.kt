package com.abdelhak.animethrone

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val ANIMES = listOf(
    "ناروتو" to "Naruto", "ناروتو شيبودن" to "Naruto Shippuuden", "ون بيس" to "One Piece",
    "دراغون بول Z" to "Dragon Ball Z", "هجوم العمالقة" to "Shingeki no Kyojin", "بليتش" to "Bleach",
    "جوجوتسو كايسن" to "Jujutsu Kaisen", "قاتل الشياطين" to "Kimetsu no Yaiba", "القناص" to "Hunter x Hunter (2011)",
    "أكاديمية بطلي" to "Boku no Hero Academia", "البرسيم الأسود" to "Black Clover", "فيري تيل" to "Fairy Tail",
    "مذكرة الموت" to "Death Note", "الخيميائي الفولاذي" to "Fullmetal Alchemist Brotherhood",
    "سولو ليفلنغ" to "Solo Leveling", "المحقق كونان" to "Detective Conan", "هايكيو" to "Haikyuu", "بلو لوك" to "Blue Lock",
    "رجل اللكمة الواحدة" to "One Punch Man", "طوكيو غول" to "Tokyo Ghoul", "رجل المنشار" to "Chainsaw Man",
    "سلام دانك" to "Slam Dunk", "كابتن ماجد" to "Captain Tsubasa", "يوغي يو" to "Yu-Gi-Oh! Duel Monsters"
)

/** توحيد الكتابة: الهمزات والتاء المربوطة والألف المقصورة */
private fun normalize(s: String) = s.trim().lowercase()
    .replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي').replace(" ", "")

@Composable
fun AnimePickerDialog(
    difficulty: Int,
    onDifficulty: (Int) -> Unit,
    onPick: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختر الأنمي") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("مستوى الخصم:")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("سهل", "متوسط", "صعب").forEachIndexed { i, t ->
                        FilterChip(selected = difficulty == i, onClick = { onDifficulty(i) }, label = { Text(t) })
                    }
                }
                Button(onClick = { onPick("عشوائي", null) }, modifier = Modifier.fillMaxWidth()) { Text("🎲 عشوائي (كل الأنميات)") }
                OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true,
                    label = { Text("ابحث بالعربية أو الإنجليزية") }, modifier = Modifier.fillMaxWidth())
                if (search.isNotBlank()) Button(onClick = { onPick(search.trim(), search.trim()) }) { Text("بحث ولعب") }
                val key = normalize(search)
                ANIMES.filter { (ar, en) -> normalize(ar).contains(key) || normalize(en).contains(key) }.forEach { (ar, en) ->
                    OutlinedButton(onClick = { onPick(ar, en) }, modifier = Modifier.fillMaxWidth()) { Text(ar) }
                }
            }
        }
    )
}
