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

import dev.fluentmai.android.feature.scores.JournalRow
import java.util.Locale

@Composable
internal fun VisitScreen(
    book: VisitBook, charts: List<ChartRecord>, snapshot: VisitSnapshot?, recap: VisitRecap?,
    select: (ChartIdentity) -> Unit, library: () -> Unit, onImport: () -> Unit, modifier: Modifier,
) {
    val goals = book.goals
    val lookup = remember(charts) { charts.associateBy { it.visitKey() } }
    var editing by remember { mutableStateOf<VisitGoal?>(null) }
    var finish by remember { mutableStateOf(false) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        item {
            Text(if (book.active) "本次出勤" else "今天想打什么？", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(if (goals.isEmpty()) "在曲库点列表加号，选几首想练的歌。" else
                "已打 " + goals.count { it.checked } + " / " + goals.size + "    ·    点目标调整达成率",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                if (!book.active) {
                    Button(onClick = { snapshot?.let(book::start) }, enabled = snapshot != null) { Text("开始出勤") }
                } else {
                    Button(onClick = onImport) { Text("导入成绩") }
                    TextButton(onClick = { finish = true }) { Text("结束") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = library) { Text("去选曲") }
            }
        }
        if (recap != null) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(when {
                            recap.first -> "首次导入 · 已建立成绩基线"
                            recap.partial -> "部分导入 · 仅列出确认的进步"
                            else -> "Rating  " + String.format(Locale.US, "%+d", recap.gain)
                        }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (!recap.first) Text("新纪录 " + recap.records.size + "    达成目标 " + recap.achieved.size +
                            "    进入 B50 " + recap.entered.size + if (recap.partial) "" else "    退出 " + recap.exited.size)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        } else if (book.active) item {
            Text("已保存出勤前成绩。打完后导入，查看这次的变化。", style = MaterialTheme.typography.bodyMedium)
        }
        itemsIndexed(goals, key = { _, g -> g.key }) { index, goal ->
            val chart = lookup[goal.key]
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (chart != null) JournalRow(chart, null, onClick = { select(ChartIdentity.from(chart)) }, showActions = false)
                else Text("暂未收录的谱面", modifier = Modifier.padding(top = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(goal.checked, onCheckedChange = { checked ->
                        book.update(goals.toMutableList().apply { set(index, goal.copy(checked = checked)) })
                    })
                    TextButton(onClick = { editing = goal }) {
                        Text((if (goal.key in recap?.achieved.orEmpty()) "达成 " else "目标 ") + goal.target + "%")
                    }
                    Spacer(Modifier.weight(1f))
                    fun move(to: Int) = book.update(goals.toMutableList().apply { add(to, removeAt(index)) })
                    IconButton(onClick = { move(index - 1) }, enabled = index > 0) { Icon(Icons.Default.KeyboardArrowUp, "上移") }
                    IconButton(onClick = { move(index + 1) }, enabled = index < goals.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, "下移") }
                    IconButton(onClick = { book.update(goals - goal) }) { Icon(Icons.Default.Close, "移除") }
                }
            }
        }
        if (recap != null && !recap.first) {
            val changes = (recap.records + recap.entered + recap.exited).distinct()
            if (changes.isNotEmpty()) item { Text("成绩变化", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 14.dp)) }
            items(changes) { id ->
                val chart = lookup[id] ?: return@items
                val now = snapshot?.scores?.get(id)?.achievement
                val before = recap.before[id]?.achievement
                Column(Modifier.fillMaxWidth().clickable { select(ChartIdentity.from(chart)) }.padding(vertical = 10.dp)) {
                    Text(chart.title, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(chart.difficulty.name, if (before == null) "新谱面" else "$before%", now?.let { "→ $it%" },
                        when (id) { in recap.entered -> "进入 B50"; in recap.exited -> "退出 B50"; else -> null }
                    ).joinToString("   "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    editing?.let { goal ->
        var input by remember { mutableStateOf(goal.target.toString()) }
        val target = input.toDoubleOrNull()?.takeIf { it in 0.0..101.0 }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("目标达成率") }, text = {
            OutlinedTextField(input, { input = it }, label = { Text("0 – 101%") }, singleLine = true, isError = target == null)
        }, confirmButton = { TextButton(enabled = target != null, onClick = {
            book.update(goals.map { if (it == goal) it.copy(target = requireNotNull(target)) else it })
            editing = null
        }) { Text("保存") } })
    }
    if (finish) AlertDialog(onDismissRequest = { finish = false }, title = { Text("结束这次出勤？") },
        text = { Text("保留清单和目标，清除勾选及本次复盘。") },
        confirmButton = { TextButton(onClick = { book.finish(); finish = false }) { Text("结束出勤") } },
        dismissButton = { TextButton(onClick = { finish = false }) { Text("继续") } })
}
