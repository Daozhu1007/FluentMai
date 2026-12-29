package dev.fluentmai.android.core.model

enum class Region(val label: String, val server: String, val game: String, val site: String?) {
    CN("国服", "cn", "舞萌DX 2027", null),
    INTL("国际服", "intl", "CiRCLE PLUS", "https://maimaidx-eng.com/maimai-mobile/"),
    JP("日服", "jp", "MAGiCAL", "https://maimaidx.jp/maimai-mobile/"),
}

data class PlayerProfile(val id: String, val region: Region, val name: String) {
    init {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,48}")) && name.isNotBlank())
        require(id != LEGACY || region == Region.CN)
    }
    val suffix get() = if (id == LEGACY) "" else "_$id"
    val databaseName get() = if (id == LEGACY) "fluentmai-phase0.db" else "fluentmai-$id.db"

    companion object {
        const val LEGACY = "default"
        val Default = PlayerProfile(LEGACY, Region.CN, "我的主卡")
    }
}

/** Regional version numbers use the chronological dxdata version index, never LXNS release IDs. */
class RegionRatingRules(val region: Region, val current: Int) {
    fun bucket(chart: ChartRecord): MaimaiRatingBucket = when {
        chart.region != region || chart.isDisabled == true || chart.chartVersion <= 0 -> MaimaiRatingBucket.INELIGIBLE
        chart.chartVersion > current && region != Region.INTL -> MaimaiRatingBucket.INELIGIBLE
        chart.chartVersion >= current - 1 -> MaimaiRatingBucket.CURRENT
        else -> MaimaiRatingBucket.OLD
    }
}
