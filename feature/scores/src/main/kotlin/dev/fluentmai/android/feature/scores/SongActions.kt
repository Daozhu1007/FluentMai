package dev.fluentmai.android.feature.scores

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.fluentmai.android.core.model.*

data class SongActions(
    val planned: Set<String> = emptySet(),
    val add: (ChartRecord, Double) -> Unit = { _, _ -> },
    val compare: @Composable (ChartRecord) -> Unit = {},
    val openImport: () -> Unit = {},
    val recent: String = "",
    val status: String = "",
    val missing: Int = 0,
    val openMissing: () -> Unit = {},
)

val LocalSongActions = staticCompositionLocalOf { SongActions() }

@Composable
fun AddGoal(chart: ChartRecord, target: Double = 100.5) {
    val actions = LocalSongActions.current
    val planned = chart.visitKey() in actions.planned
    IconButton(onClick = { actions.add(chart, target) }, enabled = !planned) {
        Icon(if (planned) Icons.Default.PlaylistAddCheck else Icons.Default.PlaylistAdd,
            if (planned) "已加入出勤" else "加入出勤", tint = if (planned) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    }
}
