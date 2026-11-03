package dev.fluentmai.android

import dev.fluentmai.android.core.importer.JapaneseConstantCatalog
import dev.fluentmai.android.core.model.*
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class ChartConstantEnrichmentTest {
    private fun chart() = ChartRecord(1, "Test", "Artist", "maimai", 180, 25500, "DX2026",
        25500, "DX2026", SongType.DX, Difficulty.MASTER, 3, "13+", 13.6, "Designer", null)

    @Test fun unchangedNumericFieldsReuseTheChartAndPreserveOtherData() {
        val chart = chart().copy(fittedConstant = 13.65)
        val result = enrichChartConstants(listOf(chart), mapOf(fittedChartKey(1, SongType.DX, 3) to 13.65), null)
        assertSame(chart, result.single())
    }

    @Test fun numericUpdatesRemainIndependentOfRefreshMessagesAndTimestamps() {
        val chart = chart()
        val jp = JapaneseConstantCatalog.parse("""[{"title":"Test","dx_lev_mas":"13+","dx_lev_mas_i":"13.7"}]""")
        val enriched = enrichChartConstants(listOf(chart), mapOf(fittedChartKey(1, SongType.DX, 3) to 13.61), jp).single()
        assertEquals(13.7, enriched.japaneseConstant)
        assertEquals(13.61, enriched.fittedConstant)
        assertEquals(chart.copy(fittedConstant = 13.61, japaneseConstant = 13.7), enriched)
    }

    @Test fun cancellationDoesNotReturnAPartiallyEnrichedCatalog() {
        val result = runCatching { enrichChartConstants(List(1024) { chart() }, null, null) { throw CancellationException() } }
        assertTrue(result.exceptionOrNull() is CancellationException)
    }
}
