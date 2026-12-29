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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.graphics.Color
import dev.fluentmai.android.feature.scores.JournalJacket
import dev.fluentmai.android.feature.scores.JournalRow
import dev.fluentmai.android.feature.settings.ThemeMode
import kotlinx.coroutines.*
import java.util.Locale

/** Debug-only design comparison. Every layout uses the same ordered fictitious achievements. */
class LayoutStudy : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val study = intent.getIntExtra("layout", 0)
        setContent {
            val examples by produceState<List<Pair<ChartRecord, ScoreRecord>>>(emptyList()) {
                value = withContext(Dispatchers.IO) {
                    RegionalCatalogStore(applicationContext).local(Region.JP).charts.filter {
                        it.levelIndex == 3 && (it.levelValue ?: 0.0) >= 13.8
                    }.shuffled(kotlin.random.Random(35)).take(12).mapIndexed { index, chart ->
                        chart to ScoreRecord("demo-$index", chart.songId, chart.title, chart.songType, chart.difficulty,
                            chart.level, 3, 100.9432 - index * .1155, null, if (index < 3) "ap" else "fc", null, "demo", 0)
                    }
                }
            }
            FluentMaiTheme(ThemeMode.SYSTEM) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.systemBarsPadding().padding(18.dp)) {
                        Text("曲库   /   MASTER", color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                        Text("日服    ·    12 张谱面", modifier = Modifier.padding(vertical = 12.dp))
                        when (study) {
                            1 -> LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(examples) { (chart, score) ->
                                    Column {
                                        JournalJacket(chart, Modifier.fillMaxWidth().aspectRatio(1f))
                                        Text(chart.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                        Text(String.format(Locale.US, "%.4f%%  ·  %s", score.achievement, chart.level))
                                    }
                                }
                            }
                            2 -> LazyColumn {
                                items(examples) { (chart, score) ->
                                    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                        JournalJacket(chart, Modifier.fillMaxWidth().aspectRatio(1.65f))
                                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                            .background(Color(0xd8172322)).padding(14.dp)) {
                                            Text(chart.title, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(String.format(Locale.US, "%.4f%%  ·  %s", score.achievement, chart.level),
                                                color = Color(0xff8fffcf), style = MaterialTheme.typography.headlineMedium)
                                        }
                                    }
                                }
                            }
                            else -> LazyColumn { items(examples) { (chart, score) -> JournalRow(chart, score, {}) } }
                        }
                    }
                }
            }
        }
    }
}
