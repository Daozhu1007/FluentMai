package dev.fluentmai.android

import dev.fluentmai.android.core.importer.JapaneseConstantCatalog
import dev.fluentmai.android.core.model.ChartRecord
import dev.fluentmai.android.core.model.fittedChartKey

/** Only numeric changes affect filtering and sorting; refresh messages/timestamps live in the detail UI. */
internal fun enrichChartConstants(charts: List<ChartRecord>, fitted: Map<String, Double>?,
    japanese: JapaneseConstantCatalog?, checkCancellation: () -> Unit = {}): List<ChartRecord> = charts.mapIndexed { index, chart ->
    if (index and 255 == 0) checkCancellation()
    val fit = fitted?.get(fittedChartKey(chart.songId, chart.songType, chart.levelIndex))
    val jp = japanese?.find(chart)
    if (chart.fittedConstant == fit && chart.japaneseConstant == jp) chart
    else chart.copy(fittedConstant = fit, japaneseConstant = jp)
}
