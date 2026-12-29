package dev.fluentmai.android.core.model

data class VisitGoal(val key: String, val target: Double = 100.5, val checked: Boolean = false)
data class VisitScore(val achievement: Double, val dx: Int?, val fc: String?, val fs: String?)
data class VisitSnapshot(
    val batchId: String?,
    val rating: Int,
    val best: Set<String>,
    val scores: Map<String, VisitScore>,
    val bestSet: MaimaiBestSet? = null,
)

fun ChartRecord.visitKey() = publicSheetId ?: ChartIdentity.from(this).stableKey()

fun visitSnapshot(
    scores: List<ScoreRecord>, charts: List<ChartRecord>, versions: List<MaimaiMajorVersion>, batchId: String?,
): VisitSnapshot {
    val matched = if (scores.isEmpty()) emptyList() else buildPlayerRecordCatalog(charts, scores).records.mapNotNull { item ->
        item.score?.let { MaimaiRatedScore(it, item.chart, item.rating) }
    }
    val best = buildMaimaiBestSet(matched, resolveCurrentMaimaiVersion(versions, charts))
    return VisitSnapshot(batchId, best.rating, best.all.mapTo(linkedSetOf()) { it.chart!!.visitKey() },
        matched.associate { it.chart!!.visitKey() to VisitScore(it.score.achievement, it.score.dxScore, it.score.fc, it.score.fs) }, best)
}

data class VisitRecap(
    val first: Boolean, val partial: Boolean, val gain: Int?, val entered: Set<String>, val exited: Set<String>,
    val records: List<String>, val achieved: Set<String>, val before: Map<String, VisitScore>,
)

fun compareVisit(before: VisitSnapshot, now: VisitSnapshot, goals: List<VisitGoal>, partial: Boolean): VisitRecap? {
    if (now.batchId == null || now.batchId == before.batchId) return null
    val first = before.scores.isEmpty()
    val missing = partial || !now.scores.keys.containsAll(before.scores.keys)
    val improved = now.scores.filter { (key, current) ->
        val prior = before.scores[key]
        !first && (prior == null || current.achievement > prior.achievement || (current.dx ?: 0) > (prior.dx ?: 0) ||
            (current.fc != null && FullComboStatus.fromWireValue(current.fc) != FullComboStatus.fromWireValue(prior.fc)) ||
            (current.fs != null && FullSyncStatus.fromWireValue(current.fs) != FullSyncStatus.fromWireValue(prior.fs)))
    }.keys.sortedByDescending { now.scores.getValue(it).achievement - (before.scores[it]?.achievement ?: 0.0) }
    val hit = goals.filter { goal ->
        (now.scores[goal.key]?.achievement ?: -1.0) >= goal.target &&
            (before.scores[goal.key]?.achievement ?: -1.0) < goal.target
    }.mapTo(linkedSetOf()) { it.key }
    return VisitRecap(first, missing, if (first || missing) null else now.rating - before.rating,
        if (first) emptySet() else now.best - before.best,
        if (first || missing) emptySet() else before.best - now.best, improved, hit, before.scores)
}
