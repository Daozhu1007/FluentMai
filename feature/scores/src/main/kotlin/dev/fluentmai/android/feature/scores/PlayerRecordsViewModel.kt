package dev.fluentmai.android.feature.scores

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fluentmai.android.core.model.ChartRecord
import dev.fluentmai.android.core.model.Difficulty
import dev.fluentmai.android.core.model.MaimaiCurrentVersion
import dev.fluentmai.android.core.model.MaimaiMajorVersion
import dev.fluentmai.android.core.model.PlateKind
import dev.fluentmai.android.core.model.PlateProgress
import dev.fluentmai.android.core.model.PlayerRecordCatalog
import dev.fluentmai.android.core.model.RatingRecommendationBucket
import dev.fluentmai.android.core.model.RatingRecommendationFilters
import dev.fluentmai.android.core.model.RatingRecommendationPriority
import dev.fluentmai.android.core.model.RatingRecommendationResult
import dev.fluentmai.android.core.model.RatingTargetBand
import dev.fluentmai.android.core.model.ScoreRecord
import dev.fluentmai.android.core.model.buildPlayerRecordCatalog
import dev.fluentmai.android.core.model.buildRatingRecommendations
import dev.fluentmai.android.core.model.calculatePlateProgress
import dev.fluentmai.android.core.model.maimaiPlateVersionFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class PlateListSort { LEVEL_DESC, TITLE_ASC, SONG_ID_ASC }

internal data class PlayerRecordsUiState(
    val availableVersions: List<MaimaiMajorVersion> = emptyList(),
    val selectedPlate: PlateKind = PlateKind.GENERAL,
    val selectedPlateVersionId: Int? = null,
    val selectedPlateDifficulty: Difficulty? = null,
    val plateIncompleteOnly: Boolean = true,
    val plateSort: PlateListSort = PlateListSort.LEVEL_DESC,
    val plateProgress: PlateProgress? = null,
    val recommendationFilters: RatingRecommendationFilters = RatingRecommendationFilters(),
    val recommendationResult: RatingRecommendationResult? = null,
    val isRecommendationWorking: Boolean = false,
    val isWorking: Boolean = false,
)

internal class PlayerRecordsViewModel(
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _uiState = MutableStateFlow(restoreState(savedStateHandle))
    val uiState: StateFlow<PlayerRecordsUiState> = _uiState.asStateFlow()

    private var catalog: PlayerRecordCatalog? = null
    private var currentVersion: MaimaiCurrentVersion? = null
    private var indexedCharts: List<ChartRecord>? = null
    private var indexedScores: List<ScoreRecord>? = null
    private var indexedMajorVersions: List<MaimaiMajorVersion>? = null
    private var plateVersions: List<MaimaiMajorVersion> = emptyList()
    private var generation = 0L
    private var indexJob: Job? = null
    private var recommendationJob: Job? = null

    fun submitCatalog(
        charts: List<ChartRecord>,
        scores: List<ScoreRecord>,
        majorVersions: List<MaimaiMajorVersion>,
        operatingVersion: MaimaiCurrentVersion?,
    ) {
        if (
            charts === indexedCharts &&
            scores === indexedScores &&
            majorVersions === indexedMajorVersions &&
            operatingVersion == currentVersion
        ) return
        indexedCharts = charts
        indexedScores = scores
        indexedMajorVersions = majorVersions
        currentVersion = operatingVersion
        val operatingVersionId = operatingVersion?.majorVersion?.id
        val requestGeneration = ++generation
        indexJob?.cancel()
        recommendationJob?.cancel()
        _uiState.update { it.copy(isWorking = true) }
        indexJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                val builtCatalog = buildPlayerRecordCatalog(charts, scores)
                val versions = (
                    majorVersions + charts.mapNotNull { chart ->
                        chart.chartVersionName
                            ?.takeIf { chart.chartVersion > 0 && it.isNotBlank() }
                            ?.let { MaimaiMajorVersion(chart.chartVersion, it.trim()) }
                    }
                    ).distinctBy { it.id }.sortedByDescending { it.id }
                builtCatalog to versions
            }
            if (requestGeneration != generation) return@launch
            catalog = result.first
            plateVersions = result.second
            val availableVersions = plateVersionsFor(_uiState.value.selectedPlate)
            val requestedVersion = _uiState.value.selectedPlateVersionId ?: operatingVersionId
            val selectedVersion = requestedVersion
                ?.takeIf { requested -> availableVersions.any { it.id == requested } }
                ?: availableVersions.firstOrNull()?.id
            _uiState.update {
                it.copy(
                    availableVersions = availableVersions,
                    selectedPlateVersionId = selectedVersion,
                    isWorking = false,
                )
            }
            persist(KEY_PLATE_VERSION, selectedVersion)
            updatePlateProgress()
            runRecommendations()
        }
    }

    fun updatePlateKind(value: PlateKind) {
        persist(KEY_PLATE_KIND, value.name)
        val versions = plateVersionsFor(value)
        val selectedVersion = _uiState.value.selectedPlateVersionId
            ?.takeIf { selected -> versions.any { it.id == selected } }
            ?: versions.firstOrNull()?.id
        persist(KEY_PLATE_VERSION, selectedVersion)
        _uiState.update {
            it.copy(
                selectedPlate = value,
                availableVersions = versions,
                selectedPlateVersionId = selectedVersion,
            )
        }
        updatePlateProgress()
    }

    fun updatePlateVersion(value: Int) {
        persist(KEY_PLATE_VERSION, value)
        _uiState.update { it.copy(selectedPlateVersionId = value) }
        updatePlateProgress()
    }

    fun updatePlateDifficulty(value: Difficulty?) {
        persist(KEY_PLATE_DIFFICULTY, value?.name)
        _uiState.update { it.copy(selectedPlateDifficulty = value) }
    }

    fun updatePlateIncompleteOnly(value: Boolean) {
        persist(KEY_PLATE_INCOMPLETE, value)
        _uiState.update { it.copy(plateIncompleteOnly = value) }
    }

    fun updatePlateSort(value: PlateListSort) {
        persist(KEY_PLATE_SORT, value.name)
        _uiState.update { it.copy(plateSort = value) }
    }

    fun updateRecommendationBucket(value: RatingRecommendationBucket) = updateRecommendationFilters {
        it.copy(bucket = value)
    }

    fun updateRecommendationPriority(value: RatingRecommendationPriority) = updateRecommendationFilters {
        it.copy(priority = value)
    }

    fun updateRecommendationTarget(band: RatingTargetBand, enabled: Boolean) = updateRecommendationFilters {
        it.copy(targetBands = if (enabled) it.targetBands + band else it.targetBands - band)
    }

    fun resetSettings() {
        updatePlateKind(PlateKind.GENERAL)
        val versions = _uiState.value.availableVersions
        val selected = currentVersion?.majorVersion?.id?.takeIf { id -> versions.any { it.id == id } } ?: versions.firstOrNull()?.id
        persist(KEY_PLATE_VERSION, selected)
        _uiState.update { it.copy(selectedPlateVersionId = selected) }
        updatePlateProgress()
        updatePlateDifficulty(null)
        updatePlateIncompleteOnly(true)
        updatePlateSort(PlateListSort.LEVEL_DESC)
        updateRecommendationFilters { RatingRecommendationFilters() }
    }

    private fun updatePlateProgress() {
        val playerCatalog = catalog ?: return
        val state = _uiState.value
        val versionId = state.selectedPlateVersionId
        val versionName = state.availableVersions.firstOrNull { it.id == versionId }?.name
        val progress = calculatePlateProgress(playerCatalog.records, state.selectedPlate, versionId, versionName)
        _uiState.update { it.copy(plateProgress = progress) }
    }

    private fun plateVersionsFor(kind: PlateKind): List<MaimaiMajorVersion> =
        plateVersions.filter { version ->
            kind == PlateKind.CONQUEROR || maimaiPlateVersionFor(version.id)?.supports(kind) == true
        }

    private fun updateRecommendationFilters(
        transform: (RatingRecommendationFilters) -> RatingRecommendationFilters,
    ) {
        val next = transform(_uiState.value.recommendationFilters)
        if (next == _uiState.value.recommendationFilters) return
        persist(KEY_RECOMMENDATION_BUCKET, next.bucket.name)
        persist(KEY_RECOMMENDATION_PRIORITY, next.priority.name)
        persist(KEY_RECOMMENDATION_TARGETS, ArrayList(next.targetBands.map { it.name }))
        _uiState.update { it.copy(recommendationFilters = next) }
        runRecommendations()
    }

    private fun runRecommendations() {
        val playerCatalog = catalog ?: return
        if (_uiState.value.isWorking) return
        val operatingVersion = currentVersion
        val filters = _uiState.value.recommendationFilters
        recommendationJob?.cancel()
        _uiState.update { it.copy(isRecommendationWorking = true) }
        recommendationJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                buildRatingRecommendations(
                    records = playerCatalog.records,
                    currentVersion = operatingVersion,
                    filters = filters,
                )
            }
            _uiState.update {
                it.copy(
                    recommendationResult = result,
                    isRecommendationWorking = false,
                )
            }
        }
    }

    private fun <T> persist(key: String, value: T?) {
        savedStateHandle[key] = value
    }

    private companion object {
        private const val KEY_PLATE_KIND = "plates.kind"
        private const val KEY_PLATE_VERSION = "plates.version"
        private const val KEY_PLATE_DIFFICULTY = "plates.difficulty"
        private const val KEY_PLATE_INCOMPLETE = "plates.incomplete"
        private const val KEY_PLATE_SORT = "plates.sort"
        private const val KEY_RECOMMENDATION_BUCKET = "recommendations.bucket"
        private const val KEY_RECOMMENDATION_PRIORITY = "recommendations.priority"
        private const val KEY_RECOMMENDATION_TARGETS = "recommendations.targets"

        private fun restoreState(handle: SavedStateHandle): PlayerRecordsUiState =
            PlayerRecordsUiState(
                selectedPlate = enumOrDefault<PlateKind>(handle[KEY_PLATE_KIND], PlateKind.GENERAL),
                selectedPlateVersionId = handle[KEY_PLATE_VERSION],
                selectedPlateDifficulty = enumOrNull<Difficulty>(handle[KEY_PLATE_DIFFICULTY]),
                plateIncompleteOnly = handle[KEY_PLATE_INCOMPLETE] ?: true,
                plateSort = enumOrDefault<PlateListSort>(handle[KEY_PLATE_SORT], PlateListSort.LEVEL_DESC),
                recommendationFilters = RatingRecommendationFilters(
                    bucket = enumOrDefault(
                        handle[KEY_RECOMMENDATION_BUCKET],
                        RatingRecommendationBucket.OLD,
                    ),
                    priority = enumOrDefault(
                        handle[KEY_RECOMMENDATION_PRIORITY],
                        RatingRecommendationPriority.EFFICIENCY,
                    ),
                    targetBands = handle.get<ArrayList<String>>(KEY_RECOMMENDATION_TARGETS)
                        ?.mapNotNull { enumOrNull<RatingTargetBand>(it) }
                        ?.toSet()
                        ?: RatingTargetBand.entries.toSet(),
                ),
            )

        private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
            name?.let { candidate -> enumValues<T>().firstOrNull { it.name == candidate } }

        private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
            enumOrNull<T>(name) ?: default
    }
}
