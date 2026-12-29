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

import android.content.Intent
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import dev.fluentmai.android.core.database.FluentMaiRepository
import dev.fluentmai.android.core.importer.*
import kotlinx.coroutines.*

internal data class SharedPages(val files: List<Uri>)

@Suppress("DEPRECATION")
internal fun Intent.sharedPages(): SharedPages? {
    if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null
    val streams = runCatching {
        val shared = if (action == Intent.ACTION_SEND_MULTIPLE) getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else listOfNotNull(getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        val clips = clipData?.let { data -> (0 until data.itemCount).mapNotNull { data.getItemAt(it).uri } }.orEmpty()
        (shared + clips + listOfNotNull(data)).filter { it.scheme == "content" }.distinct()
    }.getOrDefault(emptyList())
    return SharedPages(streams)
}

private fun Context.readPage(uri: Uri): String {
    require(uri.scheme == "content" && uri.authority != packageName + ".updates")
    val bytes = java.io.ByteArrayOutputStream()
    requireNotNull(contentResolver.openInputStream(uri)).buffered().use { input ->
        val chunk = ByteArray(32768)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            check(bytes.size() + n <= 24 * 1024 * 1024)
            bytes.write(chunk, 0, n)
        }
    }
    return bytes.toString("UTF-8")
}

@Composable
internal fun OfflineImportScreen(
    card: PlayerProfile, catalog: RegionalCatalog?, store: RegionalCatalogStore, repository: FluentMaiRepository,
    scores: List<ScoreRecord>, incoming: SharedPages?, consume: () -> Unit, busy: (Boolean) -> Unit,
    imported: suspend (Boolean) -> Unit, modifier: Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(card.id) { context.getSharedPreferences("overseas_player" + card.suffix, Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(player.getString("name", null)) }
    var status by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var acknowledged by remember { mutableStateOf(false) }
    var pages by remember { mutableStateOf(incoming?.files.orEmpty()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) { pages = files; preview = null; status = "" }
    }
    LaunchedEffect(incoming) {
        incoming?.let {
            preview = null
            acknowledged = false
            pages = it.files
            if (pages.isEmpty()) status = "收到的是网址。请在浏览器下载页面，再从下载内容分享已保存的文件。"
            consume()
        }
    }
    fun load() {
        val loaded = catalog ?: return
        val chosen = pages
        if (working || chosen.isEmpty()) return
        working = true
        busy(true)
        preview = null
        acknowledged = false
        status = "正在核对文件…"
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    require(chosen.size <= 16) { "count" }
                    val parser = OfflineScores(loaded, store.parser.legacySongs)
                    val parsed = chosen.map { uri ->
                        try { parser.parse(context.readPage(uri)) }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { ScorePage(skipped = 1) }
                    }
                    require(parsed.any { it.records.isNotEmpty() || it.player != null })
                    OfflineScores.preview(parsed, card, name, scores)
                }
                preview = result
                status = ""
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (e: Exception) {
                status = when (e.message) {
                    "region" -> "文件所属区服与当前档案不同，请先切换档案。"
                    "players" -> "发现不同玩家的资料，请分批导入。"
                    "count" -> "一次最多选择 16 个文件。"
                    else -> "未找到可读取的成绩。请确认已保存完整网页或导出正确的 JSON，再重试。"
                }
            } finally { working = false; busy(false) }
        }
    }
    LaunchedEffect(pages, catalog != null, incoming) { if (incoming == null && pages.isNotEmpty() && catalog != null) load() }
    DisposableEffect(Unit) { onDispose { busy(false) } }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(card.region.game, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(name?.let { "上次导入玩家  $it" } ?: "在浏览器登录并选卡，成绩留在本机。")
        OutlinedButton(onClick = {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(card.region.site!!))) }
            catch (_: Exception) { status = "无法打开浏览器" }
        }) { Text("打开 " + card.region.label + " maimai DX NET") }
        Text("保存个人主页和 Music Record（楽曲別）的各难度成绩页。在浏览器“下载内容”里多选并分享给 FluentMai，或在下方选取。导入后请妥善处理保存的网页。",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !working, modifier = Modifier.fillMaxWidth()) {
            Text("选择网页或 DXRating JSON")
        }
        Text("HTML · MHTML · JSON    每份最大 24 MB", style = MaterialTheme.typography.labelSmall)
        if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
        if (!working && pages.isNotEmpty() && preview == null) TextButton(onClick = ::load) { Text("重新读取") }
        preview?.let { p ->
            HorizontalDivider()
            Text("导入预览", style = MaterialTheme.typography.titleLarge)
            Text(card.region.label + "  ·  " + (p.player ?: "玩家未知") + "  →  " + card.name)
            Text("新增 " + p.batch.inserted + "     提升 " + p.batch.updated + "     重复 " + p.batch.skippedDuplicate + "     异常 " + p.batch.rejected)
            val missing = Difficulty.entries - p.coverage
            Text("已读取  " + p.coverage.sortedBy { it.ordinal }.joinToString(" · ") { it.name }.ifEmpty { "仅资料页" },
                style = MaterialTheme.typography.bodyMedium)
            if (missing.isNotEmpty()) Text("未覆盖  " + missing.joinToString(" · ") { it.name })
            if (p.partial) Text("按部分导入处理。保留原有最佳成绩和未覆盖的谱面。", color = MaterialTheme.colorScheme.primary)
            if (p.needsConfirmation) Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(acknowledged, onCheckedChange = { acknowledged = it })
                Text("玩家或区服信息不完整，或与原档案不一致。我确认所选文件都属于当前档案。", style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = {
                if (!working) {
                    working = true
                    busy(true)
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { repository.savePreview(p) }
                            p.player?.let { player.edit().putString("name", it).apply(); name = it }
                            preview = null
                            pages = emptyList()
                            status = "已导入 " + p.changes.size + " 条变化"
                            imported(p.partial)
                        } catch (c: CancellationException) { throw c }
                        catch (_: Exception) { status = "保存失败，请重试。" }
                        finally { working = false; busy(false) }
                    }
                }
            }, enabled = !working && (!p.needsConfirmation || acknowledged)) { Text("确认导入") }
        }
    }
}
