package dev.fluentmai.android

import dev.fluentmai.android.core.database.FluentMaiRepository
import dev.fluentmai.android.core.model.*

/** Loaded on IO and published together; DAO result conversion/grouping never runs on the UI thread. */
internal data class PlayerStateSnapshot(
    val scores: List<ScoreRecord>,
    val playCounts: List<ChartPlayCount>,
    val quarantine: List<QuarantineRecord>,
    val ratingHistory: List<RatingHistoryEntry>,
    val playRecords: List<PlayRecord>,
    val lastImport: ImportBatch?,
) {
    companion object {
        suspend fun load(repository: FluentMaiRepository) = PlayerStateSnapshot(
            repository.scores(), repository.playCounts(), repository.quarantineRecords(),
            repository.ratingHistory(), repository.playRecords(), repository.latestImportBatch(),
        )
    }
}
