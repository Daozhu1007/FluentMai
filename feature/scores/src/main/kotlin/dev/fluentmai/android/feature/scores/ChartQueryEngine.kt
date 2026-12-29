package dev.fluentmai.android.feature.scores

import dev.fluentmai.android.core.model.ChartRecord
import dev.fluentmai.android.core.model.japaneseConstantGap
import dev.fluentmai.android.core.model.ChartIdentity
import dev.fluentmai.android.core.model.AchievementRank
import dev.fluentmai.android.core.model.Difficulty
import dev.fluentmai.android.core.model.FullComboStatus
import dev.fluentmai.android.core.model.FullSyncStatus
import dev.fluentmai.android.core.model.ScoreRecord
import dev.fluentmai.android.core.model.SongAliasCatalog
import dev.fluentmai.android.core.model.SongType
import dev.fluentmai.android.core.model.buildPlayerRecordCatalog
import dev.fluentmai.android.core.model.maimaiVersionReferenceFor
import dev.fluentmai.android.core.model.sssPlusTapGreatTolerance

internal data class ChartQueryFilters(
    val searchQuery: String = "",
    val levelQuery: String = "",
    val constantMin: Double? = null,
    val constantMax: Double? = null,
    val difficulties: Set<Difficulty> = emptySet(),
    val genre: ChartGenreFilter = ChartGenreFilter.All,
    val version: ChartVersionFilter = ChartVersionFilter.All,
    val status: ChartStatusFilter = ChartStatusFilter.All,
    val songType: SongType? = null,
    val achievementMin: Double? = null,
    val achievementMax: Double? = null,
    val rank: AchievementRank? = null,
    val fullCombo: FullComboStatus? = null,
    val fullSync: FullSyncStatus? = null,
    val sort: ChartSort = ChartSort.ConstantDesc,
    val favorite: FavoriteFilter = FavoriteFilter.All,
)

internal data class ChartQueryItem(
    val chart: ChartRecord,
    val score: ScoreRecord?,
)

internal data class ChartQueryResult(
    val items: List<ChartQueryItem> = emptyList(),
    val matchingCount: Int = 0,
    val stats: ChartQueryStats = ChartQueryStats(),
)

internal data class ChartQueryStats(
    val totalCharts: Int = 0,
    val playedCharts: Int = 0,
    val rankCounts: Map<AchievementRank, Int> = emptyMap(),
    val fullComboCounts: Map<FullComboStatus, Int> = emptyMap(),
    val fullSyncCounts: Map<FullSyncStatus, Int> = emptyMap(),
) {
    val unplayedCharts: Int get() = (totalCharts - playedCharts).coerceAtLeast(0)
}

internal class ChartQueryEngine private constructor(
    private val entries: List<IndexedChart>,
    val buildTimings: ChartQueryBuildTimings,
) {
    val valueScale = ThumbnailValueScale.fromCharts(entries.map { it.chart })
    // Keep only three orders of references, not a copy of chart data per filter/search.
    private val sortOrders = object : LinkedHashMap<ChartSort, List<IndexedChart>>(4, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ChartSort, List<IndexedChart>>?) = size > 3
    }
    @Synchronized private fun ordered(sort: ChartSort): List<IndexedChart> =
        sortOrders.getOrPut(sort) { entries.sortedWith(sort.comparator()) }

    fun query(
        filters: ChartQueryFilters,
        currentVersion: Int,
        limit: Int = 500,
        favorites: Set<String> = emptySet(),
        checkCancellation: () -> Unit = {},
    ): ChartQueryResult {
        require(limit >= 0)
        val normalizedQuery = normalizeQuery(filters.searchQuery)
        val designerAliases = designerAliasesFor(normalizedQuery)
        val levelMatcher = ChartLevelMatcher(filters.levelQuery)
        val items = ArrayList<ChartQueryItem>(minOf(limit, entries.size))
        val ranks = IntArray(AchievementRank.entries.size)
        val combos = IntArray(FullComboStatus.entries.size)
        val syncs = IntArray(FullSyncStatus.entries.size)
        var matched = 0
        var played = 0
        ordered(filters.sort).forEachIndexed { index, entry ->
            if (index and 255 == 0) checkCancellation()
            val matches = (filters.difficulties.isEmpty() || entry.chart.difficulty in filters.difficulties) &&
                filters.genre.matches(entry.normalizedGenre) &&
                filters.version.matches(entry.chart, currentVersion) &&
                levelMatcher.matches(entry.chart) &&
                filters.matchesConstant(entry.chart.levelValue) &&
                entry.matchesSearch(normalizedQuery, designerAliases) &&
                filters.status.matches(entry.score) &&
                (filters.songType == null || entry.chart.songType == filters.songType) &&
                filters.matchesScore(entry) &&
                (filters.favorite == FavoriteFilter.All || filters.favorite.matches(entry.stableKey in favorites))
            if (!matches) return@forEachIndexed
            matched++
            if (items.size < limit) items += ChartQueryItem(entry.chart, entry.score)
            if (entry.score != null) played++
            entry.rank?.let { ranks[it.ordinal]++ }
            entry.fullCombo?.let { combos[it.ordinal]++ }
            entry.fullSync?.let { syncs[it.ordinal]++ }
        }
        return ChartQueryResult(
            items = items,
            matchingCount = matched,
            stats = ChartQueryStats(
                totalCharts = matched,
                playedCharts = played,
                rankCounts = AchievementRank.entries.filter { ranks[it.ordinal] > 0 }.associateWith { ranks[it.ordinal] },
                fullComboCounts = FullComboStatus.entries.filter { combos[it.ordinal] > 0 }.associateWith { combos[it.ordinal] },
                fullSyncCounts = FullSyncStatus.entries.filter { syncs[it.ordinal] > 0 }.associateWith { syncs[it.ordinal] },
            ),
        )
    }

    companion object {
        fun create(
            charts: List<ChartRecord>,
            scores: List<ScoreRecord>,
            aliases: SongAliasCatalog = SongAliasCatalog.Empty,
        ): ChartQueryEngine {
            val startedAt = System.nanoTime()
            val recordsByIdentity = buildPlayerRecordCatalog(charts, scores).records
                .associateBy { it.identity }
            val recordsReadyAt = System.nanoTime()
            val normalizedSearchTexts = normalizeSearchCorpus(
                charts.map { chart ->
                    listOf(
                        chart.title,
                        chart.artist,
                        chart.genre,
                        chart.noteDesigner,
                        chart.songVersionName.orEmpty(),
                        chart.chartVersionName.orEmpty(),
                        chart.bpm?.toString().orEmpty(),
                        chart.publicSongId ?: chart.songId.toString(),
                        chart.publicSheetId.orEmpty(),
                        "${chart.songId}-${chart.songType.name}-${chart.difficulty.name}",
                        chart.difficulty.name,
                        chart.songType.name,
                    ).plus(aliases.aliasesFor(chart.songId))
                        .joinToString(SEARCH_FIELD_SEPARATOR)
                },
            )
            val searchReadyAt = System.nanoTime()
            val entries = charts.mapIndexed { index, chart ->
                val playerRecord = recordsByIdentity[ChartIdentity.from(chart)]
                IndexedChart(
                    chart = chart,
                    score = playerRecord?.score,
                    rating = playerRecord?.rating,
                    sssPlusTolerance = chart.sssPlusTapGreatTolerance(),
                    normalizedGenre = normalizeSearchKey(chart.genre),
                    normalizedTitle = normalizedSearchTexts[index]
                        .substringBefore(SEARCH_FIELD_SEPARATOR),
                    searchableText = normalizedSearchTexts[index],
                )
            }
            val entriesReadyAt = System.nanoTime()
            return ChartQueryEngine(
                entries = entries,
                buildTimings = ChartQueryBuildTimings(
                    recordsMillis = (recordsReadyAt - startedAt).nanosToMillis(),
                    searchMillis = (searchReadyAt - recordsReadyAt).nanosToMillis(),
                    entriesMillis = (entriesReadyAt - searchReadyAt).nanosToMillis(),
                ),
            )
        }
    }
}

internal data class ChartQueryBuildTimings(
    val recordsMillis: Long,
    val searchMillis: Long,
    val entriesMillis: Long,
)

private fun Long.nanosToMillis(): Long = this / 1_000_000L

private fun ChartQueryFilters.matchesConstant(value: Double?): Boolean =
    (constantMin == null || (value != null && value >= constantMin)) &&
        (constantMax == null || (value != null && value <= constantMax))

private fun ChartQueryFilters.matchesScore(entry: IndexedChart): Boolean {
    val score = entry.score
    if (achievementMin != null && (score == null || score.achievement < achievementMin)) return false
    if (achievementMax != null && (score == null || score.achievement > achievementMax)) return false
    if (rank != null && entry.rank != rank) return false
    if (fullCombo != null && entry.fullCombo != fullCombo) return false
    if (fullSync != null && entry.fullSync != fullSync) return false
    return true
}

internal data class IndexedChart(
    val chart: ChartRecord,
    val score: ScoreRecord?,
    val rating: Int?,
    val sssPlusTolerance: Int?,
    val normalizedGenre: String,
    val normalizedTitle: String,
    val searchableText: String,
    val stableKey: String = ChartIdentity.from(chart).stableKey(),
    val rank: AchievementRank? = score?.let { AchievementRank.fromAchievement(it.achievement) },
    val fullCombo: FullComboStatus? = FullComboStatus.fromWireValue(score?.fc),
    val fullSync: FullSyncStatus? = FullSyncStatus.fromWireValue(score?.fs),
    val japaneseGap: Double? = chart.japaneseConstantGap(),
    val fitGap: Double? = chart.fitGap(),
) {
    fun matchesSearch(normalizedQuery: String, designerAliases: Set<String>): Boolean =
        normalizedQuery.isBlank() ||
            searchableText.contains(normalizedQuery) ||
            designerAliases.any(searchableText::contains)
}

private const val SEARCH_FIELD_SEPARATOR = "\u0000"
private const val SEARCH_CHART_SEPARATOR = "\u0001"

private fun normalizeSearchCorpus(texts: List<String>): List<String> {
    if (texts.isEmpty()) return emptyList()
    val normalized = normalizeSimplifiedSearchKey(texts.joinToString(SEARCH_CHART_SEPARATOR))
        .split(SEARCH_CHART_SEPARATOR)
    return if (normalized.size == texts.size) normalized else texts.map(::normalizeQuery)
}

internal enum class ChartStatusFilter(val label: String) {
    All("全部"),
    Played("已游玩"),
    Missing("未游玩");

    fun matches(score: ScoreRecord?): Boolean =
        when (this) {
            All -> true
            Played -> score != null
            Missing -> score == null
        }
}

internal enum class ChartGenreFilter(val label: String) {
    All("全部分区"),
    Maimai("舞萌区"),
    OngekiChunithm("中二/音击区"),
    VocaloidNiconico("VOCALOID & NICONICO"),
    Touhou("东方区"),
    GameVariety("GAME & VARIETY"),
    PopsAnime("POPS & ANIME"),
    Utage("宴会场");

    fun matches(normalizedGenre: String): Boolean =
        when (this) {
            All -> true
            Maimai -> normalizedGenre == "maimai"
            OngekiChunithm -> normalizedGenre.contains("オンゲキ") ||
                normalizedGenre.contains("chunithm") ||
                normalizedGenre.contains("中二") ||
                normalizedGenre.contains("音击")
            VocaloidNiconico -> normalizedGenre.contains("vocaloid") ||
                normalizedGenre.contains("niconico") ||
                normalizedGenre.contains("ボーカロイド")
            Touhou -> normalizedGenre.contains("東方") || normalizedGenre.contains("东方")
            GameVariety -> normalizedGenre.contains("ゲーム") ||
                normalizedGenre.contains("バラエティ") ||
                normalizedGenre.contains("game") ||
                normalizedGenre.contains("variety")
            PopsAnime -> normalizedGenre.contains("pops") ||
                normalizedGenre.contains("アニメ") ||
                normalizedGenre.contains("anime")
            Utage -> normalizedGenre.contains("宴会") || normalizedGenre.contains("utage")
        }
}

internal enum class ChartVersionFilter(val label: String, private val versionId: Int? = null) {
    All("全部版本"),
    Dx2027("舞萌DX 2027", 26000),
    Dx2026("舞萌DX 2026", 25500),
    Dx2025("舞萌DX 2025", 25000),
    Dx2024("舞萌DX 2024", 24000),
    Dx2023("舞萌DX 2023", 23000),
    Dx2022("舞萌DX 2022", 22000),
    Dx2021("舞萌DX 2021", 21000),
    Dx("DX时代", 20000),
    Finale("FiNALE · 輝", 19900),
    MilkPlus("MiLK PLUS · 雪", 19500),
    Milk("MiLK · 白", 19000),
    MurasakiPlus("MURASAKi PLUS · 菫", 18500),
    Murasaki("MURASAKi · 紫", 18000),
    PinkPlus("PiNK PLUS · 櫻", 17000),
    Pink("PiNK · 桃", 16000),
    OrangePlus("ORANGE PLUS · 暁", 15000),
    Orange("ORANGE · 橙", 14000),
    GreenPlus("GreeN PLUS · 檄", 13000),
    Green("GreeN · 超", 12000),
    MaimaiPlus("maimai PLUS · 真", 11000),
    Maimai("maimai · 真", 10000),
    Classic("旧框时代"),
    Overseas27("MAGiCAL", 100028),
    Overseas26("CiRCLE PLUS", 100027),
    Overseas25("CiRCLE", 100026),
    Overseas24("PRiSM PLUS", 100025),
    Overseas23("PRiSM", 100024),
    Overseas22("BUDDiES PLUS", 100023),
    Overseas21("BUDDiES", 100022),
    Overseas20("FESTiVAL PLUS", 100021),
    Overseas19("FESTiVAL", 100020),
    Overseas18("UNiVERSE PLUS", 100019),
    Overseas17("UNiVERSE", 100018),
    Overseas16("Splash PLUS", 100017),
    Overseas15("Splash", 100016),
    Overseas14("maimaiでらっくす PLUS", 100015),
    Overseas13("maimaiでらっくす", 100014),
    Overseas12("FiNALE", 100013),
    Overseas11("MiLK PLUS", 100012),
    Overseas10("MiLK", 100011),
    Overseas9("MURASAKi PLUS", 100010),
    Overseas8("MURASAKi", 100009),
    Overseas7("PiNK PLUS", 100008),
    Overseas6("PiNK", 100007),
    Overseas5("ORANGE PLUS", 100006),
    Overseas4("ORANGE", 100005),
    Overseas3("GreeN PLUS", 100004),
    Overseas2("GreeN", 100003),
    Overseas1("maimai PLUS", 100002),
    Overseas0("maimai", 100001);

    companion object {
        fun forRegion(region: dev.fluentmai.android.core.model.Region) = entries.filter {
            it == All || ((it.versionId ?: 0) >= 100001) == (region != dev.fluentmai.android.core.model.Region.CN)
        }
    }

    fun matches(chart: ChartRecord, currentVersion: Int): Boolean =
        when (this) {
            All -> true
            Classic -> chart.majorVersionId()?.let { it < 20000 } == true
            else -> if ((versionId ?: 0) >= 100001) chart.chartVersion == versionId else chart.majorVersionId() == versionId
        }
}

private fun ChartRecord.majorVersionId(): Int? =
    maimaiVersionReferenceFor(chartVersion.takeIf { it > 0 } ?: songVersion)?.versionId

internal enum class ChartSort(val label: String) {
    ConstantDesc("定数降序"),
    ConstantAsc("定数升序"),
    ToleranceAsc("容错升序"),
    ToleranceDesc("容错降序"),
    RatingDesc("Rating 降序"),
    RatingAsc("Rating 升序"),
    SongIdAsc("歌曲 ID"),
    SongIdDesc("歌曲 ID 降序"),
    FittedAsc("水鱼拟合升序"),
    FittedDesc("水鱼拟合降序"),
    JapaneseConstantAsc("日服定数升序"),
    JapaneseConstantDesc("日服定数降序"),
    JapaneseGapAsc("国日差值升序"),
    JapaneseGapDesc("国日差值降序"),
    FitGapAsc("拟合分差升序"),
    FitGapDesc("拟合分差降序"),
    VersionDesc("曲库版本降序"),
    VersionAsc("曲库版本升序"),
    AchievementAsc("成绩升序"),
    AchievementDesc("成绩降序"),
    PlayCountAsc("PC 升序"),
    PlayCountDesc("PC 降序"),
    TitleAsc("曲名升序"),
    TitleDesc("曲名降序");

    val ascending get() = name.endsWith("Asc")
    val kind get() = when (this) {
        ConstantAsc, ConstantDesc -> ChartSortKind.Constant
        JapaneseConstantAsc, JapaneseConstantDesc -> ChartSortKind.JapaneseConstant
        JapaneseGapAsc, JapaneseGapDesc -> ChartSortKind.JapaneseGap
        ToleranceAsc, ToleranceDesc -> ChartSortKind.Tolerance
        RatingAsc, RatingDesc -> ChartSortKind.Rating
        SongIdAsc, SongIdDesc -> ChartSortKind.SongId
        VersionAsc, VersionDesc -> ChartSortKind.Version
        AchievementAsc, AchievementDesc -> ChartSortKind.Achievement
        PlayCountAsc, PlayCountDesc -> ChartSortKind.PlayCount
        TitleAsc, TitleDesc -> ChartSortKind.Title
        FittedAsc, FittedDesc -> ChartSortKind.Fitted
        FitGapAsc, FitGapDesc -> ChartSortKind.FitGap
    }

    companion object {
        fun select(kind: ChartSortKind, ascending: Boolean) = entries.first { it.kind == kind && it.ascending == ascending }
    }

    fun comparator(): Comparator<IndexedChart> {
        val primary = when (this) {
            JapaneseConstantAsc -> compareBy<IndexedChart> { it.chart.japaneseConstant ?: Double.POSITIVE_INFINITY }
            JapaneseConstantDesc -> compareByDescending<IndexedChart> { it.chart.japaneseConstant ?: Double.NEGATIVE_INFINITY }
            JapaneseGapAsc -> compareBy<IndexedChart> { it.japaneseGap ?: Double.POSITIVE_INFINITY }
            JapaneseGapDesc -> compareByDescending<IndexedChart> { it.japaneseGap ?: Double.NEGATIVE_INFINITY }
            PlayCountAsc -> compareBy<IndexedChart> { it.score?.playCount == null }
                .thenBy { it.score?.playCount ?: 0 }
            PlayCountDesc -> compareBy<IndexedChart> { it.score?.playCount == null }
                .thenByDescending { it.score?.playCount ?: 0 }
            FittedAsc -> compareBy<IndexedChart> { it.chart.fittedConstant ?: Double.POSITIVE_INFINITY }
            FittedDesc -> compareByDescending<IndexedChart> { it.chart.fittedConstant ?: Double.NEGATIVE_INFINITY }
            FitGapAsc -> compareBy<IndexedChart> { it.fitGap ?: Double.POSITIVE_INFINITY }
            FitGapDesc -> compareByDescending<IndexedChart> { it.fitGap ?: Double.NEGATIVE_INFINITY }
            RatingAsc -> compareBy<IndexedChart> { it.rating ?: Int.MAX_VALUE }
            SongIdDesc -> compareByDescending<IndexedChart> { it.chart.songId }.thenBy { it.chart.levelIndex }
            ConstantDesc -> compareByDescending<IndexedChart> { it.chart.levelValue ?: -1.0 }
                .thenByDescending { it.chart.levelIndex }
                .thenBy { it.normalizedTitle }
            ConstantAsc -> compareBy<IndexedChart> { it.chart.levelValue ?: 999.0 }
                .thenBy { it.chart.levelIndex }
                .thenBy { it.normalizedTitle }
            ToleranceAsc -> compareBy<IndexedChart> { it.sssPlusTolerance ?: Int.MAX_VALUE }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            ToleranceDesc -> compareByDescending<IndexedChart> { it.sssPlusTolerance ?: Int.MIN_VALUE }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            RatingDesc -> compareByDescending<IndexedChart> { it.rating ?: -1 }
                .thenByDescending { it.score?.achievement ?: -1.0 }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            SongIdAsc -> compareBy<IndexedChart> { it.chart.songId }
                .thenBy { it.chart.songType.ordinal }
                .thenBy { it.chart.levelIndex }
            VersionDesc -> compareByDescending<IndexedChart> { it.chart.chartVersion }
                .thenByDescending { it.chart.songVersion }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            VersionAsc -> compareBy<IndexedChart> { it.chart.chartVersion }
                .thenBy { it.chart.songVersion }
                .thenBy { it.chart.levelValue ?: 999.0 }
            AchievementAsc -> compareBy<IndexedChart> { it.score?.achievement ?: 999.0 }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            AchievementDesc -> compareByDescending<IndexedChart> { it.score?.achievement ?: -1.0 }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            TitleAsc -> compareBy<IndexedChart> { it.normalizedTitle }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
            TitleDesc -> compareByDescending<IndexedChart> { it.normalizedTitle }
                .thenByDescending { it.chart.levelValue ?: -1.0 }
        }
        return primary
            .thenBy { it.chart.songId }
            .thenBy { it.chart.songType.ordinal }
            .thenBy { it.chart.levelIndex }
    }
}

internal enum class ChartSortKind(val label: String) {
    Constant("定数"), JapaneseConstant("日服定数"), JapaneseGap("国日差值"), Fitted("水鱼拟合"), FitGap("拟合分差"), Tolerance("容错"),
    Rating("Rating"), SongId("歌曲 ID"), Version("曲库版本"), Achievement("成绩"), PlayCount("PC"), Title("曲名")
}

private fun ChartRecord.fitGap(): Double? = fittedConstant?.let { fitted -> levelValue?.minus(fitted) }

/** Parse the user's level once, rather than regex/normalize/parse it for every chart. */
private class ChartLevelMatcher(query: String) {
    private val text = query.trim()
    private val unrestricted = text.isBlank() || !isValidLevelQuery(text)
    private val exact = text.contains('.')
    private val numeric = text.toDoubleOrNull()
    private val plus = text.endsWith('+')
    private val base = text.removeSuffix("+").toIntOrNull()
    fun matches(chart: ChartRecord): Boolean {
        if (unrestricted) return true
        if (exact && numeric != null) return chart.levelValue?.let { kotlin.math.abs(it - numeric) < .0001 } == true
        if (chart.level.equals(text, ignoreCase = true)) return true
        if (base != null) {
            val value = chart.levelValue ?: return false
            return if (plus) value >= base + .6 - .0001 && value <= base + .9 + .0001
            else value >= base - .0001 && value <= base + .5 + .0001
        }
        return false
    }
}

private val EXACT_CONSTANT_PATTERN = Regex("^(?:[1-9]|1[0-5])\\.\\d$")
internal fun isValidLevelQuery(query: String): Boolean {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return true
    if (EXACT_CONSTANT_PATTERN.matches(trimmed)) {
        return trimmed.toDoubleOrNull()?.let { it in 1.0..15.0 } == true
    }
    if (trimmed.endsWith('+')) {
        return trimmed.dropLast(1).toIntOrNull()?.let { it in 1..14 } == true
    }
    return trimmed.toIntOrNull()?.let { it in 1..15 } == true
}

private fun designerAliasesFor(query: String): Set<String> =
    when {
        query.contains("沙发太") || query.contains("沙發太") ->
            setOf("サファ太").map(::normalizeQuery).toSet()
        query.contains("哈皮") ->
            setOf("はっぴー").map(::normalizeQuery).toSet()
        query.contains("73") ||
            query.contains("shichimi") ||
            query.contains("シチミ") ||
            query.contains("七味") ->
            setOf(
                "7.3ghz",
                "シチミッピー",
                "シチミヘルツ",
                "しちみへるつ",
                "超七味星人",
            ).map(::normalizeQuery).toSet()
        else -> emptySet()
    }
