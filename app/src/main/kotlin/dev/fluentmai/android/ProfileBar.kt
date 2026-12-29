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

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.filled.ArrowBack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileBar(
    store: ProfileStore, locked: Boolean, importing: Boolean, showProfiles: Boolean, show: (Boolean) -> Unit,
    openImport: () -> Unit, closeImport: () -> Unit,
) {
    val card = store.current
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (importing) IconButton(onClick = closeImport) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        Row(Modifier.weight(1f).clickable(enabled = !locked) { show(true) }.heightIn(min = 48.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = scheme.primary, shape = RoundedCornerShape(7.dp)) {
                Text(card.region.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
            }
            Text(card.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false))
            if (!locked) Icon(Icons.Default.ExpandMore, "切换档案", Modifier.size(20.dp))
        }
        if (!importing) TextButton(onClick = openImport) {
            Icon(Icons.Default.Download, null, Modifier.size(20.dp))
            Text(if (locked) "  查看进度" else "  导入")
        } else Text("导入成绩", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
    }
    if (showProfiles && !locked) {
        var selected by remember { mutableStateOf<PlayerProfile?>(null) }
        var editing by remember { mutableStateOf(false) }
        var removing by remember { mutableStateOf(false) }
        var region by remember { mutableStateOf(card.region) }
        var name by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { show(false) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("玩家档案", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { selected = null; name = ""; editing = true }) { Text("添加档案") }
                    }
                }
                Region.entries.forEach { server ->
                    item {
                        Text(server.label + "   ·   " + server.game, color = scheme.primary, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
                    }
                    items(store.profiles.filter { it.region == server }, key = { it.id }) { entry ->
                        Row(Modifier.fillMaxWidth().clickable { store.switchTo(entry); show(false) }.heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (card == entry) Icon(Icons.Default.Check, "当前档案", tint = scheme.primary)
                            Text(entry.name, Modifier.weight(1f).padding(horizontal = 8.dp))
                            IconButton(onClick = { selected = entry; region = entry.region; name = entry.name; editing = true }) {
                                Icon(Icons.Default.Edit, "重命名", Modifier.size(19.dp))
                            }
                            if (entry != card) IconButton(onClick = { selected = entry; removing = true }) {
                                Icon(Icons.Default.DeleteOutline, "删除档案", Modifier.size(20.dp))
                            }
                        }
                    }
                    item {
                        TextButton(onClick = { region = server; selected = null; name = ""; editing = true }) {
                            Icon(Icons.Default.Add, null)
                            Text("添加" + server.label + "档案")
                        }
                    }
                }
                item { Text("切换至其他档案后可删除旧档案。", modifier = Modifier.padding(vertical = 18.dp),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
            }
        }
        if (editing) AlertDialog(onDismissRequest = { editing = false },
            title = { Text(if (selected == null) "添加档案" else "重命名档案") },
            text = {
                Column {
                    if (selected == null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Region.entries.forEach { server ->
                            FilterChip(selected = region == server, onClick = { region = server }, label = { Text(server.label) })
                        }
                    }
                    OutlinedTextField(name, { name = it.take(24) }, singleLine = true, label = { Text("档案名称") },
                        placeholder = { Text("例如，东京主卡") })
                }
            }, confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val old = selected
                    editing = false
                    if (old != null) store.rename(old, name) else store.create(region, name)
                    show(false)
                }) { Text("保存") }
            }, dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } })
        if (removing) AlertDialog(onDismissRequest = { removing = false },
            title = { Text("删除「" + selected?.name + "」？") },
            text = { Text("该档案的本地成绩、历史、出勤和凭据会永久删除。此操作无法撤销。") },
            confirmButton = { TextButton(onClick = { store.delete(requireNotNull(selected)); removing = false }) { Text("永久删除", color = scheme.error) } },
            dismissButton = { TextButton(onClick = { removing = false }) { Text("保留") } })
    }
}
