package dev.fluentmai.android.core.upload

import dev.fluentmai.android.core.model.Difficulty

/** A remote rejection is not evidence that the player's local score is invalid. */
data class SkippedUploadScore(
    val title: String,
    val type: String,
    val levelIndex: Int,
    val reason: String,
) {
    val label: String
        get() = "$title / $type / ${Difficulty.fromLevelIndex(levelIndex)?.name?.replace("RE_MASTER", "Re:MASTER") ?: levelIndex}"
}

internal fun String.isUnsupportedChartMessage(): Boolean =
    UNSUPPORTED_CHART_ENGLISH.containsMatchIn(this) || UNSUPPORTED_CHART_CHINESE.containsMatchIn(this)

internal data class LxnsRejectedChart(val id: Int, val type: String, val levelIndex: Int)

internal fun String.lxnsRejectedChart(): LxnsRejectedChart? {
    val match = LXNS_REJECTED_CHART.find(this) ?: return null
    return LxnsRejectedChart(
        id = match.groupValues[1].toIntOrNull() ?: return null,
        type = match.groupValues[2].lowercase(),
        levelIndex = match.groupValues[3].toIntOrNull() ?: return null,
    )
}

private val UNSUPPORTED_CHART_ENGLISH = Regex(
    """\b(?:(?:difficulty|chart|song|music)\s+(?:(?:was|is)\s+)?(?:not\s+found|does\s+not\s+exist|not\s+supported)|(?:unknown|unsupported|unrecognized)\s+(?:difficulty|chart|song|music))\b""",
    RegexOption.IGNORE_CASE,
)
private val UNSUPPORTED_CHART_CHINESE = Regex(
    """(?:未找到|未收录|不支持|不存在)(?:乐曲|曲目|歌曲|谱面|难度)|(?:乐曲|曲目|歌曲|谱面|难度)[^，。\n]{0,100}(?:未找到|未收录|不存在|暂不支持)|未找到乐曲[^\n]{0,100}的难度""",
)
private val LXNS_REJECTED_CHART = Regex(
    """invalid\s+score\s*\(\s*id:\s*(\d+)\s*,\s*type:\s*(standard|dx)\s*,\s*level_index:\s*(\d+)\s*\)""",
    RegexOption.IGNORE_CASE,
)
