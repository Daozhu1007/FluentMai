package dev.fluentmai.android.feature.scores

import androidx.lifecycle.SavedStateHandle
import dev.fluentmai.android.core.model.RatingRecommendationBucket
import dev.fluentmai.android.core.model.RatingRecommendationFilters
import dev.fluentmai.android.core.model.RatingRecommendationPriority
import dev.fluentmai.android.core.model.RatingTargetBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRecordsViewModelTest {
    @Test
    fun recommendationFiltersRestoreFromSavedStateIncludingAllTargetsOff() {
        val handle = SavedStateHandle()
        val original = PlayerRecordsViewModel(handle)
        assertEquals(RatingRecommendationFilters(), original.uiState.value.recommendationFilters)

        original.updateRecommendationBucket(RatingRecommendationBucket.CURRENT)
        original.updateRecommendationPriority(RatingRecommendationPriority.SUCCESS_RATE)
        RatingTargetBand.entries.forEach { original.updateRecommendationTarget(it, false) }

        val restored = PlayerRecordsViewModel(handle).uiState.value.recommendationFilters
        assertEquals(RatingRecommendationBucket.CURRENT, restored.bucket)
        assertEquals(RatingRecommendationPriority.SUCCESS_RATE, restored.priority)
        assertTrue(restored.targetBands.isEmpty())
    }
}
