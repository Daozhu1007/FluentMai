package dev.fluentmai.android.feature.scores

import androidx.compose.runtime.compositionLocalOf

/** Refresh metadata is separate from numeric chart data: progress/timestamps never rebuild search indexes. */
data class ConstantSyncStatus(
    val fittedUpdatedAt: Long?,
    val japaneseCheckedAt: Long?,
    val japaneseSourceModifiedAt: Long?,
    val japaneseStatus: String,
)

val LocalConstantSyncStatus = compositionLocalOf<ConstantSyncStatus?> { null }
