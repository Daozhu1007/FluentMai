package dev.fluentmai.android

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fluentmai.android.core.model.*
import androidx.compose.ui.platform.LocalContext
import dev.fluentmai.android.core.database.*
import dev.fluentmai.android.core.importer.RegionalCatalog
import kotlinx.coroutines.*
import java.util.Locale

private data class Compared(val server: String, val constant: String, val scores: List<String>)

@Composable
internal fun AcrossServers(
    chart: ChartRecord, profiles: ProfileStore, currentScores: List<ScoreRecord>, store: RegionalCatalogStore,
    china: suspend () -> SongCatalogSnapshot?,
) {
    val context = LocalContext.current
    val cards = profiles.profiles
    val current = profiles.current
    val result by produceState<List<Compared>>(emptyList(), chart, cards, currentScores) {
        value = emptyList()
        value = withContext(Dispatchers.IO) {
            Region.entries.map { region ->
                try {
                    val catalog = if (region == Region.CN) china()?.catalog?.let {
                        RegionalCatalog(region, it.charts(), it.majorVersions(), SongAliasCatalog.Empty, "")
                    } else store.local(region)
                    val other = if (chart.region == region) chart else catalog?.equivalent(chart)
                    if (other == null) {
                        val similar = catalog?.charts?.any { it.title == chart.title && it.levelIndex == chart.levelIndex && it.songType == chart.songType }
                        Compared(region.label, "—", listOf(if (similar == false) "未收录" else "数据缺失"))
                    } else {
                        val entries = cards.filter { it.region == region }.map { card ->
                            ensureActive()
                            val scores = if (card.id == current.id) currentScores else {
                                val db = FluentMaiDatabase.create(context, card)
                                try { FluentMaiRepository(db).scores() } finally { db.close() }
                            }
                            val map = matchChartsForScores(catalog?.charts ?: listOf(other), scores)
                            val best = scores.filter { map[it.id]?.let(ChartIdentity::from) == ChartIdentity.from(other) }.maxByOrNull { it.achievement }
                            val label = when {
                                best != null -> String.format(Locale.ROOT, "%.4f%%", best.achievement)
                                scores.isEmpty() -> "未导入"
                                else -> "未游玩"
                            }
                            card.name + "   " + label
                        }
                        Compared(region.label, other.levelValue?.toString() ?: "未知", entries.ifEmpty { listOf("未建档案") })
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { Compared(region.label, "—", listOf("数据缺失")) }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp)) {
        Text("跨服对照", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (result.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 18.dp))
        result.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text(row.server, Modifier.width(72.dp))
                Text(row.constant, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    row.scores.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun ReviewScores(records: List<ScoreRecord>, charts: List<ChartRecord>, resolve: (ScoreRecord, ChartRecord) -> Unit, close: () -> Unit) {
    var selection by remember { mutableStateOf<Pair<ScoreRecord, ChartRecord>?>(null) }
    AlertDialog(onDismissRequest = close, title = { Text("待确认成绩") }, text = {
        LazyColumn {
            item { Text("以下成绩尚未匹配唯一谱面。原始记录已保留，请核对区服和难度后更新曲库或重新导入。") }
            items(records) { score ->
                Text(score.title + "  " + score.songType.name + "  " + score.difficulty.name + "\n" + score.achievement + "%",
                    modifier = Modifier.padding(top = 12.dp))
                if (score.songId == null) charts.filter {
                    it.region == Region.CN && it.title == score.title && it.songType == score.songType && it.levelIndex == score.levelIndex
                }.forEach { chart ->
                    TextButton(onClick = { selection = score to chart }) {
                        Text("匹配到 " + chart.artist + " · #" + chart.songId)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("关闭") } })
    selection?.let { (score, chart) ->
        AlertDialog(onDismissRequest = { selection = null },
            title = { Text("确认匹配谱面？") },
            text = { Text(chart.title + " · " + chart.artist + " · #" + chart.songId + "\n该操作将更新旧成绩的谱面标识。") },
            confirmButton = { TextButton(onClick = { selection = null; resolve(score, chart) }) { Text("确认") } },
            dismissButton = { TextButton(onClick = { selection = null }) { Text("取消") } })
    }
}
