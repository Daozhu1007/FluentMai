package dev.fluentmai.android.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fluentmai.android.core.model.QuarantineRecord

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChanged: (ThemeMode) -> Unit,
    automaticUpdates: Boolean = true,
    onAutomaticUpdatesChanged: (Boolean) -> Unit = {},
    experimentalFeatures: Boolean = false,
    onExperimentalFeaturesChanged: (Boolean) -> Unit = {},
    appVersion: String,
    quarantineCount: Int,
    records: List<QuarantineRecord>,
    onBack: (() -> Unit)? = null,
    scrollToTopRequestId: Int = 0,
    modifier: Modifier = Modifier,
    efficientPc: Boolean = true,
    onEfficientPcChanged: (Boolean) -> Unit = {},
    onEditThumbnail: () -> Unit = {},
    onEditDetails: () -> Unit = {},
    onResetSettings: () -> Unit = {},
    showChinaOptions: Boolean = true,
    importBatteryStatus: String = "无法读取电池优化状态",
    onOpenImportBatterySettings: () -> Unit = {},
    importBatterySettingsEnabled: Boolean = true,
) {
    var showQuarantine by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var handledScrollToTopRequestId by remember { mutableStateOf(scrollToTopRequestId) }
    LaunchedEffect(scrollToTopRequestId) {
        if (scrollToTopRequestId != handledScrollToTopRequestId) {
            handledScrollToTopRequestId = scrollToTopRequestId
            listState.animateScrollToItem(0)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                onBack?.let { callback ->
                    IconButton(onClick = callback) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回工具箱")
                    }
                }
                Text(text = "设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        item {
            AppearanceSection(themeMode, onThemeModeChanged)
        }
        if (showChinaOptions) item {
            androidx.compose.material3.Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("后台导入保护", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(importBatteryStatus, style = MaterialTheme.typography.bodyMedium)
                    Text("电池优化豁免是可选设置，可能有助于熄屏导入，实际效果因手机而异。",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onOpenImportBatterySettings, enabled = importBatterySettingsEnabled) {
                        Text("前往系统设置")
                    }
                }
            }
        }
        item {
            androidx.compose.material3.Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("自定义组件", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    listOf("谱面缩略框" to onEditThumbnail, "谱面详情页" to onEditDetails).forEach { (label, edit) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            TextButton(onClick = edit) { Text("修改") }
                        }
                    }
                }
            }
        }
        if (showChinaOptions) item {
            androidx.compose.material3.Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val label = if (efficientPc) "效率优先" else "全部爬取"
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("国服游玩次数同步", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    SettingsToggle(efficientPc, onEfficientPcChanged, label)
                }
            }
        }
        if (showChinaOptions) item {
            DiagnosticSection(
                quarantineCount = quarantineCount,
                records = records,
                showQuarantine = showQuarantine,
                onToggleQuarantine = { showQuarantine = !showQuarantine },
            )
        }
            item {
                AboutSection(appVersion = appVersion)
            }
            item { ExperimentalSection(experimentalFeatures, onExperimentalFeaturesChanged, automaticUpdates, onAutomaticUpdatesChanged, onResetSettings) }
        }
    }
}

@Composable
private fun DiagnosticSection(
    quarantineCount: Int,
    records: List<QuarantineRecord>,
    showQuarantine: Boolean,
    onToggleQuarantine: () -> Unit,
) {
    androidx.compose.material3.Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "诊断", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(text = "隔离记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (quarantineCount == 0) "当前没有解析失败或未知格式记录。" else "$quarantineCount 条记录被保留用于排查导入问题。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilterChip(
                    selected = showQuarantine,
                    onClick = onToggleQuarantine,
                    label = { Text(if (showQuarantine) "收起" else "查看") },
                    enabled = quarantineCount > 0,
                )
            }
            if (showQuarantine) {
                if (records.isEmpty()) {
                    Text(
                        text = "没有隔离记录。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    records.take(20).forEach { record ->
                        QuarantineRow(record)
                    }
                    if (records.size > 20) {
                        Text(
                            text = "仅显示前 20 条，完整记录仍保存在本地数据库。",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuarantineRow(record: QuarantineRecord) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = record.reason,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "难度 ${record.difficulty?.name ?: "未知"} · 指纹 ${record.rawFingerprint.take(16)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AboutSection(appVersion: String) {
    androidx.compose.material3.Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "关于", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(text = "FluentMai", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                text = "v$appVersion · 本地优先的舞萌 DX 成绩导入、查询与上传工具",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AboutLine(label = "开发者", value = "Limitime")
            AboutLine(label = "邮箱", value = "Daozhu1007@outlook.com")
            AboutLine(label = "项目", value = "Daozhu1007 / FluentMai-Android")
            Text(
                text = "FluentMai 是独立的社区工具，与 SEGA、华立、Diving Fish、LXNS 官方均无从属关系。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
