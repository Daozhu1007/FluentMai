package dev.fluentmai.android.feature.scores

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

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val difficultyCodes = listOf("BAS", "ADV", "EXP", "MAS", "Re:M")

@Composable
fun JournalJacket(chart: ChartRecord, modifier: Modifier) {
    val color = chart.difficulty.accentColor()
    val wash = androidx.compose.ui.graphics.Brush.linearGradient(listOf(
        color.copy(alpha = .26f), MaterialTheme.colorScheme.primary.copy(alpha = .13f)))
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(wash), contentAlignment = Alignment.Center) {
        Text(chart.title.take(1), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        AsyncImage(model = chart.artworkUrl ?: "https://assets2.lxns.net/maimai/jacket/" + chart.songId + ".png",
            contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun JournalRow(
    chart: ChartRecord, score: ScoreRecord?, onClick: () -> Unit, showActions: Boolean = true,
    rank: Int? = null, favorite: Boolean = false, song: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val color = chart.difficulty.accentColor()
    val code = difficultyCodes.getOrNull(chart.levelIndex).orEmpty()
    val type = if (chart.songType == SongType.DX) "DX" else "SD"
    val meta = if (song) chart.artist else "$type  $code " + chart.level
    val extra = if (!song && score != null) {
        listOfNotNull(score.fc?.uppercase(), chart.levelValue?.let { "R " + calculateDxRating(it, score.achievement, score.fc) })
            .joinToString("  ·  ")
    } else chart.chartVersionName ?: maimaiVersionNameFor(chart.chartVersion) ?: chart.bpm?.let { "$it BPM" }.orEmpty()
    val value = when {
        song -> chart.bpm?.let { "$it BPM" }.orEmpty()
        score != null -> String.format(Locale.US, "%.4f%%", score.achievement)
        else -> chart.levelValue?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
    }
    val large = LocalDensity.current.fontScale > 1.25f
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 72.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (rank != null && !large) Text(rank.toString().padStart(2, '0'), modifier = Modifier.width(25.dp),
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        JournalJacket(chart, Modifier.size(54.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(chart.title, fontWeight = FontWeight.Bold, maxLines = if (large) 2 else 1,
                style = MaterialTheme.typography.titleMedium, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (favorite) Icon(Icons.Default.Star, "已收藏", Modifier.padding(end = 4.dp).size(14.dp), tint = colors.secondary)
                if (!song) {
                    Box(Modifier.size(4.dp, 12.dp).background(color, RoundedCornerShape(1.dp)))
                    Spacer(Modifier.width(6.dp))
                }
                Text(meta, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    color = colors.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
            }
            if (large) Text(listOf(value, extra).filter { it.isNotBlank() }.joinToString("   "),
                color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (!large) {
            Column(Modifier.padding(start = 8.dp).widthIn(max = 114.dp), horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(value, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (score != null && !song) colors.primary else colors.onSurface)
                Text(extra, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant)
            }
        }
        if (showActions) AddGoal(chart)
    }
    HorizontalDivider(Modifier.padding(start = if (rank != null) 90.dp else 66.dp),
        thickness = .5.dp, color = colors.outlineVariant.copy(alpha = .6f))
}

@Composable
internal fun JournalTab(title: String, active: Boolean, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.clickable(onClick = select).heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            color = if (active) colors.primary else colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
        Box(Modifier.width(26.dp).height(3.dp).background(if (active) colors.primary else Color.Transparent))
    }
}

@Composable
fun ScoresScreen(
    scores: List<ScoreRecord>,
    charts: List<ChartRecord>,
    majorVersions: List<MaimaiMajorVersion>,
    onOpenPlayedCharts: () -> Unit = {},
    onOpenPlates: () -> Unit = {},
    onOpenRecommendations: () -> Unit = {},
    onOpenB50Poster: (() -> Unit)? = null,
    onChartSelected: (ChartIdentity) -> Unit = {},
    scrollToTopRequestId: Int = 0,
    calculated: MaimaiBestSet? = null, isLoading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val profile = LocalProfile.current
    val actions = LocalSongActions.current
    val colors = MaterialTheme.colorScheme
    val best = calculated ?: remember(scores, charts, majorVersions, isLoading) {
        if (isLoading) buildPlayerBestSet(emptyList(), emptyList(), emptyList())
        else buildPlayerBestSet(scores, charts, majorVersions)
    }
    val state = rememberLazyGridState()
    var current by rememberSaveable { mutableStateOf(false) }
    var handled by remember { mutableStateOf(scrollToTopRequestId) }
    LaunchedEffect(scrollToTopRequestId) {
        if (handled != scrollToTopRequestId) { handled = scrollToTopRequestId; state.animateScrollToItem(0) }
    }
    val rows = if (current) best.newBest else best.oldBest
    LazyVerticalGrid(GridCells.Adaptive(355.dp), modifier.fillMaxSize(), state,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Surface(color = if (colors.background.luminance() > .5) Color(0xff143933) else Color(0xff203A36),
                    contentColor = Color.White, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("DX RATING", color = Color(0xff91E8CF), fontSize = 12.sp, letterSpacing = 2.sp,
                                fontWeight = FontWeight.Bold)
                            AnimatedContent(best.rating, label = "Rating") {
                                Text(if (it == 0) "—" else it.toString(), fontWeight = FontWeight.Black,
                                    fontSize = 42.sp, letterSpacing = (-1).sp)
                            }
                            if (actions.recent.isNotBlank()) Text(actions.recent, style = MaterialTheme.typography.labelMedium)
                        }
                        Column(Modifier.clickable(onClick = onOpenPlayedCharts).padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.End) {
                            Text(profile.region.game, style = MaterialTheme.typography.labelLarge, color = Color(0xffBDE6DA))
                            Text(scores.size.toString() + " 张已玩  ›", style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                if (profile.region == Region.CN) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onOpenRecommendations) { Icon(Icons.Default.TrendingUp, null); Text("  推分建议") }
                    TextButton(onClick = onOpenPlates) { Icon(Icons.Default.EmojiEvents, null); Text("  牌子进度") }
                    if (onOpenB50Poster != null) TextButton(onClick = onOpenB50Poster) { Text("B50 海报") }
                }
                if (actions.missing > 0) TextButton(onClick = actions.openMissing) { Text("待确认成绩  " + actions.missing + "  ›") }
                if (!isLoading && scores.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    JournalTab("旧谱 B35  ·  " + best.oldBest.size, !current) { current = false }
                    JournalTab("新谱 B15  ·  " + best.newBest.size, current) { current = true }
                }
            }
        }
        if (isLoading) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(vertical = 22.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("正在整理成绩…", Modifier.padding(top = 12.dp))
            }
        }
        if (!isLoading && rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 34.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (scores.isEmpty()) "还没有成绩" else if (charts.isEmpty()) "正在加载曲库…" else "该分组暂无成绩",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(if (profile.region == Region.CN) "通过微信授权或手动导入，查看个人最佳成绩和推分建议。"
                    else "从浏览器分享保存的成绩页，或导入 DXRating 导出文件。", color = colors.onSurfaceVariant)
                Button(onClick = actions.openImport) { Text("导入成绩") }
            }
        }
        itemsIndexed(rows, key = { _, row -> row.score.id }) { index, row ->
            row.chart?.let { chart ->
                JournalRow(chart, row.score, { onChartSelected(ChartIdentity.from(chart)) }, rank = index + 1, showActions = false)
            }
        }
    }
}
