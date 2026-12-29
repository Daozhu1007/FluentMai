package dev.fluentmai.android.feature.scores

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.fluentmai.android.core.model.ChartIdentity
import dev.fluentmai.android.core.model.Difficulty
import dev.fluentmai.android.core.model.RatingRecommendation
import dev.fluentmai.android.core.model.RatingRecommendationAvailability
import dev.fluentmai.android.core.model.RatingRecommendationBucket
import dev.fluentmai.android.core.model.RatingRecommendationPriority
import dev.fluentmai.android.core.model.RatingTargetBand
import java.util.Locale

@Composable
internal fun RatingRecommendationsContent(
    state: PlayerRecordsUiState,
    viewModel: PlayerRecordsViewModel,
    onChartSelected: (ChartIdentity) -> Unit,
    destination: PlayerProgressDestination,
    onDestinationChanged: (PlayerProgressDestination) -> Unit,
    onBack: () -> Unit,
    scrollToTopRequestId: Int,
    modifier: Modifier,
) {
    val filters = state.recommendationFilters
    val result = state.recommendationResult
    val listState = rememberLazyListState()
    var handledScrollToTop by remember { mutableIntStateOf(scrollToTopRequestId) }
    LaunchedEffect(scrollToTopRequestId) {
        if (scrollToTopRequestId != handledScrollToTop) {
            handledScrollToTop = scrollToTopRequestId
            listState.animateScrollToItem(0)
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回首页")
                    }
                    Text("推分建议", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                PlayerProgressSwitch(destination, onDestinationChanged)
            }
        }
        item {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RecommendationChoice(
                        heading = "版本范围",
                        choices = RatingRecommendationBucket.entries,
                        selected = filters.bucket,
                        label = { it.label },
                        onSelect = viewModel::updateRecommendationBucket,
                    )
                    RecommendationChoice(
                        heading = "推荐优先级",
                        choices = RatingRecommendationPriority.entries,
                        selected = filters.priority,
                        label = { it.label },
                        onSelect = viewModel::updateRecommendationPriority,
                    )
                    Column {
                        Text("目标评级", style = MaterialTheme.typography.titleSmall)
                        for (band in RatingTargetBand.entries) {
                            val enabled = band in filters.targetBands
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .toggleable(enabled, role = Role.Switch) {
                                        viewModel.updateRecommendationTarget(band, it)
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(band.label, modifier = Modifier.weight(1f))
                                Switch(checked = enabled, onCheckedChange = null)
                            }
                        }
                    }
                }
            }
        }
        when {
            filters.targetBands.isEmpty() -> item { RecommendationNote("请开启至少一个目标评级。") }
            state.isWorking || state.isRecommendationWorking || result == null -> item {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            result.availability == RatingRecommendationAvailability.CURRENT_VERSION_UNAVAILABLE -> item {
                RecommendationNote("暂时无法确定当前版本。")
            }
            result.availability == RatingRecommendationAvailability.BUCKET_EMPTY -> item {
                RecommendationNote("${filters.bucket.label} 暂无可用于计算的成绩。")
            }
            result.availability == RatingRecommendationAvailability.FITTED_BASELINE_UNAVAILABLE -> item {
                RecommendationNote("B50 暂无水鱼拟合数据。曲库同步后会自动重新计算。")
            }
            else -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("推荐谱面", style = MaterialTheme.typography.titleLarge)
                        RecommendationNote(
                            "${filters.bucket.label} 门槛 ${result.bucketCutoffRating} · 拟合 Rating 上限 ${result.fittedRatingLimit}",
                        )
                        if (result.fittedBestSetSize < result.bestSetSize) {
                            RecommendationNote("B50 中 ${result.fittedBestSetSize}/${result.bestSetSize} 张有拟合数据，上限按已有数据计算。")
                        }
                    }
                }
                if (result.recommendations.isEmpty()) {
                    item { RecommendationNote("当前条件下没有符合要求的谱面。") }
                }
                items(result.recommendations, key = { it.identity.stableKey() }) { recommendation ->
                    RecommendationCard(recommendation, filters.priority) { onChartSelected(recommendation.identity) }
                }
            }
        }
    }
}

@Composable
private fun <T> RecommendationChoice(
    heading: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(heading, style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = selected == choice,
                    onClick = { onSelect(choice) },
                    shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                    label = { Text(label(choice)) },
                )
            }
        }
    }
}

@Composable
private fun RecommendationCard(
    recommendation: RatingRecommendation,
    priority: RatingRecommendationPriority,
    onOpen: () -> Unit,
) {
    val chart = recommendation.chart
    val difficulty = if (chart.difficulty == Difficulty.RE_MASTER) "Re:MASTER" else chart.difficulty.name
    ElevatedCard(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().chartCardOutline(),
        colors = chartCardColors(),
        elevation = chartCardElevation(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(chart.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                AddGoal(chart, recommendation.targetAchievement)
            }
            RecommendationNote("$difficulty · ${chart.songType.divingFishName} · 定数 ${chart.levelValue}")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    RecommendationNote("目标评级")
                    Text(
                        "${recommendation.targetRank.displayName} · ${String.format(Locale.US, "%.4f%%", recommendation.targetAchievement)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    RecommendationNote("预计增加 Rating")
                    Text(
                        "+${recommendation.estimatedGain}",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            RecommendationNote(
                when (priority) {
                    RatingRecommendationPriority.EFFICIENCY -> "拟合分差 ${String.format(Locale.US, "%+.4f", recommendation.fitGap)}"
                    RatingRecommendationPriority.SUCCESS_RATE -> "目标拟合 Rating ${recommendation.fittedRating}"
                },
            )
        }
    }
}

@Composable
private fun RecommendationNote(message: String) {
    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}
