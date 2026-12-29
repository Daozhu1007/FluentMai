package dev.fluentmai.android.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RatingRecommendationsTest {
    private val version = MaimaiCurrentVersion(
        majorVersion = MaimaiMajorVersion(25_500, "舞萌DX 2026"),
        source = MaimaiCurrentVersionSource.CATALOG_VERSION_TABLE,
        chartVersionEndExclusive = 26_000,
    )

    @Test
    fun selectedBucketUsesItsOwnRealCutoffAndBothBucketsSupplyTheFittedLimit() {
        val old = record(1, 13.0, 12.0, achievement = 100.5)
        val new = record(2, 13.0, 13.5, achievement = 100.5, chartVersion = 25_500)
        val oldTarget = record(3, 13.5, 13.0)
        val newTarget = record(4, 13.5, 13.0, chartVersion = 25_750)
        val futureChart = record(5, 14.0, 12.0, chartVersion = 26_000)
        val records = listOf(old, new, oldTarget, newTarget, futureChart)

        for ((bucket, chart) in listOf(
            RatingRecommendationBucket.OLD to oldTarget,
            RatingRecommendationBucket.CURRENT to newTarget,
        )) {
            val result = buildRatingRecommendations(records, version, RatingRecommendationFilters(bucket = bucket))
            val suggestion = result.recommendations.single()
            val cutoff = calculateDxRating(13.0, 100.5)
            assertEquals(chart.identity, suggestion.identity)
            assertEquals(cutoff, result.bucketCutoffRating)
            assertEquals(calculateDxRating(13.5, 100.5) + 3, result.fittedRatingLimit)
            assertEquals(100.5, suggestion.targetAchievement)
            assertEquals(calculateDxRating(13.5, 100.5) - cutoff, suggestion.estimatedGain)
        }
    }

    @Test
    fun realCutoffIsStrictAndFittedLimitIncludesExactlyThreeExtraPoints() {
        val baseline = record(1, 12.0, 12.0, achievement = 100.5)
        val exactLimit = record(2, 13.0, 12.14)
        val overLimit = record(3, 13.0, 12.2)
        val equalCutoff = record(4, 12.0, 11.0)
        val noFit = record(5, 15.0, null)
        val locked = record(6, 14.0, 11.0, locked = true)
        val completed = record(7, 12.0, 11.0, achievement = 100.5)
        val filters = RatingRecommendationFilters(targetBands = setOf(RatingTargetBand.SSS_PLUS))
        val result = buildRatingRecommendations(
            listOf(baseline, exactLimit, overLimit, equalCutoff, noFit, locked, completed),
            version,
            filters,
        )

        assertEquals(listOf(exactLimit.identity), result.recommendations.map { it.identity })
        assertEquals(result.fittedRatingLimit, result.recommendations.single().fittedRating)
    }

    @Test
    fun eachRatingBandUsesItsSpecifiedThresholds() {
        val baseline = record(1, 12.0, 14.0, achievement = 100.5)
        val candidate = record(2, 13.0, 12.0)
        val records = listOf(baseline, candidate)
        val expected = mapOf(
            RatingTargetBand.SSS_PLUS to 100.5,
            RatingTargetBand.SSS to 100.0,
            RatingTargetBand.BELOW_SSS to 99.5,
        )
        for ((band, target) in expected) {
            val result = buildRatingRecommendations(records, version, RatingRecommendationFilters(targetBands = setOf(band)))
            assertEquals(target, result.recommendations.single().targetAchievement)
        }
        assertTrue(
            buildRatingRecommendations(records, version, RatingRecommendationFilters(targetBands = emptySet()))
                .recommendations.isEmpty(),
        )
    }

    @Test
    fun lowerRatingBandSearchesTheWholeHalfPointGridAndSkipsAchievedTargets() {
        val baseline = record(1, 12.0, 14.0, achievement = 98.0, locked = true)
        val candidate = record(2, 12.0, 12.0, achievement = 98.0)
        val result = buildRatingRecommendations(
            listOf(baseline, candidate),
            version,
            RatingRecommendationFilters(
                priority = RatingRecommendationPriority.SUCCESS_RATE,
                targetBands = setOf(RatingTargetBand.BELOW_SSS),
            ),
        )
        val suggestion = result.recommendations.single()
        assertEquals(candidate.identity, suggestion.identity)
        assertEquals(98.5, suggestion.targetAchievement)
        assertEquals(AchievementRank.S_PLUS, suggestion.targetRank)
    }

    @Test
    fun returnsThreeDistinctChartsOrderedByTheSelectedMetric() {
        val baseline = record(1, 12.0, 14.0, achievement = 100.5)
        val candidates = listOf(
            record(2, 14.0, 12.0),
            record(3, 13.0, 11.5),
            record(4, 13.5, 12.5),
            record(5, 13.0, 12.9),
        )
        val records = listOf(baseline) + candidates + candidates.first()
        val filters = RatingRecommendationFilters(targetBands = setOf(RatingTargetBand.SSS_PLUS))
        val efficiency = buildRatingRecommendations(records, version, filters)
        val success = buildRatingRecommendations(
            records, version, filters.copy(priority = RatingRecommendationPriority.SUCCESS_RATE),
        )
        assertEquals(listOf(2, 3, 4), efficiency.recommendations.map { it.chart.songId })
        assertEquals(listOf(3, 2, 4), success.recommendations.map { it.chart.songId })
    }

    @Test
    fun fittedBaselineUsesOnlyTheActualBestThirtyFiveAndBestFifteen() {
        val oldBest = (1..35).map { record(it, 12.0, 13.0, achievement = 100.5) }
        val currentBest = (101..115).map { record(it, 12.0, null, achievement = 100.5, chartVersion = 25_500) }
        val outsideBest = record(200, 11.0, 14.0, achievement = 100.5)
        val result = buildRatingRecommendations(oldBest + currentBest + outsideBest, version)
        assertEquals(calculateDxRating(13.0, 100.5) + 3, result.fittedRatingLimit)
        assertEquals(50, result.bestSetSize)
        assertEquals(35, result.fittedBestSetSize)
    }

    @Test
    fun targetSearchRetainsExistingApBonusInBothRatings() {
        val original = record(1, 13.5, 13.5, achievement = 100.5, chartVersion = 25_506)
        val ap = original.copy(score = requireNotNull(original.score).copy(fc = "ap"))
        val current = resolveCurrentMaimaiVersion(listOf(MaimaiMajorVersion(26000, "舞萌DX 2027")), emptyList())
        val filters = RatingRecommendationFilters(bucket = RatingRecommendationBucket.CURRENT)
        val result = buildRatingRecommendations(listOf(ap), current, filters)
        assertEquals(304, result.bucketCutoffRating)
        assertEquals(307, result.fittedRatingLimit)
        assertEquals(303, buildRatingRecommendations(listOf(original), current, filters).bucketCutoffRating)
    }

    @Test
    fun unavailableInputsDoNotProduceInventedBaselines() {
        val noFit = record(1, 12.0, null, achievement = 100.5)
        assertEquals(
            RatingRecommendationAvailability.CURRENT_VERSION_UNAVAILABLE,
            buildRatingRecommendations(listOf(noFit), null).availability,
        )
        assertEquals(
            RatingRecommendationAvailability.BUCKET_EMPTY,
            buildRatingRecommendations(emptyList(), version).availability,
        )
        assertEquals(
            RatingRecommendationAvailability.FITTED_BASELINE_UNAVAILABLE,
            buildRatingRecommendations(listOf(noFit), version).availability,
        )
    }

    private fun record(
        id: Int,
        constant: Double,
        fitted: Double?,
        achievement: Double? = null,
        chartVersion: Int = 24_000,
        locked: Boolean = false,
    ): PlayerChartRecord {
        val chart = ChartRecord(
            songId = id, title = "Song $id", artist = "Artist", genre = "maimai", bpm = 180,
            songVersion = chartVersion, songVersionName = null, chartVersion = chartVersion, chartVersionName = null,
            songType = SongType.DX, difficulty = Difficulty.MASTER, levelIndex = Difficulty.MASTER.levelIndex,
            level = "13", levelValue = constant, noteDesigner = "Designer", notes = null,
            isLocked = locked, fittedConstant = fitted,
        )
        val score = achievement?.let {
            ScoreRecord(
                id = "score-$id", songId = id, title = chart.title, songType = chart.songType,
                difficulty = chart.difficulty, level = chart.level, levelIndex = chart.levelIndex,
                achievement = it, dxScore = null, fc = null, fs = null, sourceBatchId = "batch", importedAt = 1L,
            )
        }
        return PlayerChartRecord(ChartIdentity.from(chart), chart, score, achievement?.let { calculateDxRating(constant, it) })
    }
}
