package com.example.tubedj

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { DjScreen() }
            }
        }
    }
}

private val MOODS = listOf("元気が出る", "しっとり", "切ない", "作業用", "ドライブ", "リラックス", "眠れる", "テンション爆上げ")
private val GENRES = listOf("J-POP", "ロック", "アニソン", "ボカロ", "シティポップ", "K-POP", "洋楽", "ジャズ", "Lo-fi", "EDM", "ヒップホップ", "クラシック")
private val ERAS = listOf("80年代", "90年代", "2000年代", "2010年代", "最新")

private fun buildQuery(request: String, moods: Set<String>, genres: Set<String>, eras: Set<String>): String {
    val parts = mutableListOf<String>()
    if (request.isNotBlank()) parts += request.trim()
    parts += genres
    parts += moods
    parts += eras.map { if (it == "最新") "2026 新曲" else it }
    if (parts.isEmpty()) return "人気曲"
    return parts.joinToString(" ") + " 曲"
}

@Composable
fun DjScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tubedj", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf(prefs.getString("apiKey", "") ?: "") }
    var showKey by remember { mutableStateOf(apiKey.isBlank()) }
    var request by remember { mutableStateOf("") }
    var moods by remember { mutableStateOf(setOf<String>()) }
    var genres by remember { mutableStateOf(setOf<String>()) }
    var eras by remember { mutableStateOf(setOf<String>()) }
    var count by remember { mutableFloatStateOf(20f) }
    var shuffle by remember { mutableStateOf(true) }
    var allowLong by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tracks by remember { mutableStateOf(listOf<Track>()) }
    var checked by remember { mutableStateOf(setOf<String>()) }

    fun doSearch() {
        if (apiKey.isBlank()) { error = "先に YouTube API キーを設定してください"; showKey = true; return }
        loading = true; error = null
        scope.launch {
            try {
                val q = buildQuery(request, moods, genres, eras)
                var list = YouTubeApi.search(q, apiKey, allowLong)
                if (shuffle) list = list.shuffled()
                list = list.take(count.toInt())
                tracks = list
                checked = list.map { it.id }.toSet()
                if (list.isEmpty()) error = "曲が見つかりませんでした。条件を変えてみてください"
            } catch (e: Exception) {
                error = "検索エラー: ${e.message}"
            } finally {
                loading = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TubeDJ", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showKey = !showKey }) { Text("APIキー") }
            }
        }

        if (showKey) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it.trim() },
                    label = { Text("YouTube Data API キー") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = {
                    prefs.edit().putString("apiKey", apiKey).apply(); showKey = false
                }) { Text("保存") }
            }
        }

        item {
            OutlinedTextField(
                value = request, onValueChange = { request = it },
                label = { Text("要望（例: 雨の日に聴きたい女性ボーカル）") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearch() }),
            )
        }

        item { ChipGroup("気分", MOODS, moods) { moods = it } }
        item { ChipGroup("ジャンル", GENRES, genres) { genres = it } }
        item { ChipGroup("年代", ERAS, eras) { eras = it } }

        item {
            Column {
                Text("曲数: ${count.toInt()}曲")
                Slider(value = count, onValueChange = { count = it }, valueRange = 5f..50f, steps = 8)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = shuffle, onCheckedChange = { shuffle = it })
                    Text("  シャッフル")
                    Spacer(Modifier.width(16.dp))
                    Switch(checked = allowLong, onCheckedChange = { allowLong = it })
                    Text("  長尺も含む")
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { doSearch() }, enabled = !loading, modifier = Modifier.weight(1f)) {
                    Text(if (loading) "選曲中…" else "選曲する")
                }
                OutlinedButton(onClick = {
                    request = ""; moods = setOf(MOODS.random()); genres = setOf(GENRES.random()); eras = emptySet()
                    doSearch()
                }, enabled = !loading) { Text("おまかせ") }
            }
        }

        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }

        if (tracks.isNotEmpty()) {
            item {
                Button(
                    onClick = { BravePlayer.play(context, tracks.filter { it.id in checked }.map { it.id }) },
                    enabled = checked.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) { Text("▶ Braveで連続再生（${checked.size}曲）", style = MaterialTheme.typography.titleMedium) }
            }
            items(tracks, key = { it.id }) { t ->
                val on = t.id in checked
                Row(
                    Modifier.fillMaxWidth().clickable { checked = if (on) checked - t.id else checked + t.id },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = { checked = if (on) checked - t.id else checked + t.id })
                    Column(Modifier.weight(1f)) {
                        Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${t.channel} ・ ${t.durationSec / 60}:${"%02d".format(t.durationSec % 60)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(title: String, options: List<String>, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o ->
                val on = o in selected
                FilterChip(
                    selected = on,
                    onClick = { onChange(if (on) selected - o else selected + o) },
                    label = { Text(o) },
                )
            }
        }
    }
}
