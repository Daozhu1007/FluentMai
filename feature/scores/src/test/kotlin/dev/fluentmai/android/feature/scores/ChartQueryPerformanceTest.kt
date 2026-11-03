package dev.fluentmai.android.feature.scores

import dev.fluentmai.android.core.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureNanoTime

/** Repeatable kernel measurements, not device frame-rate claims or a timing-sensitive CI gate. */
class ChartQueryPerformanceTest {
    @Test fun visibleLimitDoesNotTruncateCountsOrCompletionStatistics() {
        val charts = performanceCharts(600)
        val engine = ChartQueryEngine.create(charts, performanceScores(charts))
        val all = engine.query(ChartQueryFilters(), 25_500, limit = 0)
        assertTrue(all.items.isEmpty())
        assertEquals(600, all.stats.totalCharts)
        assertEquals(300, all.stats.playedCharts)
        assertEquals(300, all.stats.rankCounts.values.sum())
        val limited = engine.query(ChartQueryFilters(), 25_500, limit = 5)
        assertEquals(5, limited.items.size)
        assertEquals(all.stats, limited.stats)
        val favorite = charts.last()
        val selected = engine.query(ChartQueryFilters(favorite = FavoriteFilter.Favorites), 25_500,
            favorites = setOf(ChartIdentity.from(favorite).stableKey()))
        assertEquals(listOf(favorite), selected.items.map { it.chart })
    }

    @Test fun cancelledSearchStopsWithoutPublishingPartialResults() {
        val engine = ChartQueryEngine.create(performanceCharts(2000), emptyList())
        var checkpoints = 0
        val result = runCatching { engine.query(ChartQueryFilters(), 25_500, checkCancellation = {
            if (++checkpoints == 3) throw kotlinx.coroutines.CancellationException("superseded search")
        }) }
        assertTrue(result.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        assertEquals(3, checkpoints)
        assertEquals(2000, engine.query(ChartQueryFilters(), 25_500).matchingCount)
    }

    @Test fun repeatedSearchAndLevelFiltersOnTenThousandCharts() {
        val charts = performanceCharts(10_000)
        val engine = ChartQueryEngine.create(charts, performanceScores(charts))
        val filters = listOf(
            ChartQueryFilters(),
            ChartQueryFilters(searchQuery = "song 2"),
            ChartQueryFilters(levelQuery = "13+"),
            ChartQueryFilters(levelQuery = "14.0"),
            ChartQueryFilters(status = ChartStatusFilter.Played),
            ChartQueryFilters(difficulties = setOf(Difficulty.MASTER, Difficulty.RE_MASTER)),
        )
        assertEquals(charts.size, engine.query(filters.first(), 25_500).matchingCount)
        repeat(5) { filters.forEach { engine.query(it, 25_500) } }
        val times = ArrayList<Long>()
        repeat(15) { filters.forEach { filter -> times += measureNanoTime { engine.query(filter, 25_500) } } }
        times.sort()
        println("CHART_QUERY_10K p50_ms=${times[times.size / 2] / 1e6} p95_ms=${times[(times.size * .95).toInt()] / 1e6}")
    }
}

internal fun performanceCharts(count: Int): List<ChartRecord> = (0 until count).map { index ->
    val difficulty = Difficulty.entries[index % Difficulty.entries.size]
    val constant = (10 + index % 50) / 10.0 + 9
    ChartRecord(
        songId = index / 5 + 1, title = "Song ${index / 5 + 1}", artist = "Artist", genre = "maimai",
        bpm = 120 + index % 100, songVersion = if (index % 3 == 0) 25_500 else 24_000,
        songVersionName = "舞萌DX2026", chartVersion = 25_500, chartVersionName = "舞萌DX2026",
        songType = if (index % 10 < 5) SongType.DX else SongType.STANDARD,
        difficulty = difficulty, levelIndex = difficulty.levelIndex,
        level = if (constant % 1 >= .6) "${constant.toInt()}+" else constant.toInt().toString(),
        levelValue = constant, noteDesigner = "Designer", notes = ChartNotes(800, 300, 80, 250, 150, 20),
        fittedConstant = constant + (index % 7 - 3) / 100.0, japaneseConstant = constant + (index % 3 - 1) / 10.0,
    )
}

internal fun performanceScores(charts: List<ChartRecord>): List<ScoreRecord> = charts.filterIndexed { i, _ -> i % 2 == 0 }
    .mapIndexed { index, chart -> ScoreRecord(
        id = "perf-$index", songId = chart.songId, title = chart.title, songType = chart.songType,
        difficulty = chart.difficulty, level = chart.level, levelIndex = chart.levelIndex,
        achievement = 97.0 + index % 40 / 10.0, dxScore = 2000,
        fc = listOf(null, "fc", "app", "unknown")[index % 4], fs = listOf(null, "fs", "fsdp")[index % 3],
        sourceBatchId = "performance-fixture", importedAt = 1, playCount = index % 90,
    ) }
