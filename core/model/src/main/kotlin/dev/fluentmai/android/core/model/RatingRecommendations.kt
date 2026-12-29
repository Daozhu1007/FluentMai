package dev.fluentmai.android.core.model

enum class RatingRecommendationBucket(val label: String, internal val ratingBucket: MaimaiRatingBucket) {
    OLD("B35", MaimaiRatingBucket.OLD),
    CURRENT("B15", MaimaiRatingBucket.CURRENT),
}

enum class RatingRecommendationPriority(val label: String) {
    EFFICIENCY("效率"),
    SUCCESS_RATE("成功率"),
}

enum class RatingTargetBand(val label: String) {
    SSS_PLUS("SSS+"),
    SSS("SSS"),
    BELOW_SSS("SSS 以下"),
}

enum class RatingRecommendationAvailability {
    AVAILABLE,
    CURRENT_VERSION_UNAVAILABLE,
    BUCKET_EMPTY,
    FITTED_BASELINE_UNAVAILABLE,
}

data class RatingRecommendationFilters(
    val bucket: RatingRecommendationBucket = RatingRecommendationBucket.OLD,
    val priority: RatingRecommendationPriority = RatingRecommendationPriority.EFFICIENCY,
    val targetBands: Set<RatingTargetBand> = RatingTargetBand.entries.toSet(),
)

data class RatingRecommendation(
    val identity: ChartIdentity,
    val chart: ChartRecord,
    val targetAchievement: Double,
    val estimatedGain: Int,
    val fittedRating: Int,
    val fitGap: Double,
) {
    val targetRank: AchievementRank
        get() = AchievementRank.fromAchievement(targetAchievement)
}

data class RatingRecommendationResult(
    val availability: RatingRecommendationAvailability,
    val bucketCutoffRating: Int? = null,
    val fittedRatingLimit: Int? = null,
    val bestSetSize: Int = 0,
    val fittedBestSetSize: Int = 0,
    val recommendations: List<RatingRecommendation> = emptyList(),
)

fun buildRatingRecommendations(
    records: List<PlayerChartRecord>,
    currentVersion: MaimaiCurrentVersion?,
    filters: RatingRecommendationFilters = RatingRecommendationFilters(),
): RatingRecommendationResult {
    if (currentVersion == null) {
        return RatingRecommendationResult(RatingRecommendationAvailability.CURRENT_VERSION_UNAVAILABLE)
    }

    val distinctRecords = records.distinctBy { it.identity }
    val bestSet = buildMaimaiBestSet(
        distinctRecords.mapNotNull { record ->
            val score = record.score ?: return@mapNotNull null
            val constant = record.chart.levelValue.validConstant() ?: return@mapNotNull null
            if (!score.achievement.isFinite()) return@mapNotNull null
            MaimaiRatedScore(score, record.chart, calculateDxRating(constant, score.achievement, score.fc))
        },
        currentVersion,
    )
    val bucketBest = when (filters.bucket) {
        RatingRecommendationBucket.OLD -> bestSet.oldBest
        RatingRecommendationBucket.CURRENT -> bestSet.newBest
    }
    val cutoff = bucketBest.lastOrNull()?.rating
        ?: return RatingRecommendationResult(RatingRecommendationAvailability.BUCKET_EMPTY)
    val fittedRatings = bestSet.all.mapNotNull { entry ->
        entry.chart?.fittedConstant.validConstant()?.let { calculateDxRating(it, entry.score.achievement, entry.score.fc) }
    }
    val limit = fittedRatings.maxOrNull()?.plus(FITTED_RATING_MARGIN)
        ?: return RatingRecommendationResult(RatingRecommendationAvailability.FITTED_BASELINE_UNAVAILABLE)

    val targets = filters.targetAchievements()
    val priority = when (filters.priority) {
        RatingRecommendationPriority.EFFICIENCY -> compareByDescending<RatingRecommendation> { it.fitGap }
        RatingRecommendationPriority.SUCCESS_RATE -> compareBy<RatingRecommendation> { it.fittedRating }
    }.thenByDescending { it.estimatedGain }
        .thenBy { it.targetAchievement }
        .thenBy { it.chart.title }
        .thenBy { it.identity.stableKey() }

    val recommendations = distinctRecords.asSequence()
        .filter {
            targets.isNotEmpty() && it.chart.isDisabled != true && it.chart.isLocked != true &&
                it.chart.ratingBucket(currentVersion) == filters.bucket.ratingBucket
        }
        .mapNotNull { record -> record.bestTarget(targets, cutoff, limit, priority) }
        .sortedWith(priority)
        .take(RECOMMENDATION_COUNT)
        .toList()

    return RatingRecommendationResult(
        availability = RatingRecommendationAvailability.AVAILABLE,
        bucketCutoffRating = cutoff,
        fittedRatingLimit = limit,
        bestSetSize = bestSet.all.size,
        fittedBestSetSize = fittedRatings.size,
        recommendations = recommendations,
    )
}

private fun PlayerChartRecord.bestTarget(
    targets: List<Double>,
    cutoff: Int,
    fittedLimit: Int,
    priority: Comparator<RatingRecommendation>,
): RatingRecommendation? {
    val constant = chart.levelValue.validConstant() ?: return null
    val fittedConstant = chart.fittedConstant.validConstant() ?: return null
    val currentAchievement = score?.achievement?.takeIf { it.isFinite() } ?: 0.0
    val gap = constant - fittedConstant
    var best: RatingRecommendation? = null

    // Targets are descending and official Rating is monotone, so lower targets
    // cannot qualify once one misses the cutoff or has already been achieved.
    for (target in targets) {
        if (target <= currentAchievement) break
        val gain = calculateDxRating(constant, target, score?.fc) - cutoff
        if (gain <= 0) break
        val fittedRating = calculateDxRating(fittedConstant, target, score?.fc)
        if (fittedRating > fittedLimit) continue
        val candidate = RatingRecommendation(identity, chart, target, gain, fittedRating, gap)
        if (best == null || priority.compare(candidate, best) < 0) best = candidate
    }
    return best
}

private fun RatingRecommendationFilters.targetAchievements(): List<Double> = buildList {
    if (RatingTargetBand.SSS_PLUS in targetBands) add(100.5)
    if (RatingTargetBand.SSS in targetBands) add(100.0)
    if (RatingTargetBand.BELOW_SSS in targetBands) {
        for (halfPoints in 199 downTo 1) add(halfPoints / 2.0)
    }
}

private fun Double?.validConstant(): Double? = this?.takeIf { it.isFinite() && it > 0.0 }

private const val FITTED_RATING_MARGIN = 3
private const val RECOMMENDATION_COUNT = 3
