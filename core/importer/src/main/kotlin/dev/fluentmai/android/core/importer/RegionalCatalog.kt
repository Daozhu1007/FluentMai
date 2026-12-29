package dev.fluentmai.android.core.importer

import dev.fluentmai.android.core.model.*
import java.text.Normalizer
import org.json.JSONArray
import org.json.JSONObject

data class RegionalCatalog(
    val region: Region,
    val charts: List<ChartRecord>,
    val versions: List<MaimaiMajorVersion>,
    val aliases: SongAliasCatalog,
    val revision: String,
) {
    val bySheet by lazy { charts.mapNotNull { c -> c.publicSheetId?.let { it to c } }.toMap() }
    private val byIdentity by lazy { charts.associateBy(ChartIdentity::from) }
    private val titles by lazy { charts.groupBy { key(it.title, it.songType, it.levelIndex) } }

    fun equivalent(chart: ChartRecord): ChartRecord? {
        val direct = chart.publicSheetId?.let(bySheet::get)
        if (direct != null) return direct
        val candidates = titles[key(chart.title, chart.songType, chart.levelIndex)].orEmpty()
        return candidates.singleOrNull { other ->
            (chart.publicSheetId == null || other.publicSheetId == null) &&
                (candidates.size == 1 || normalized(other.artist) == normalized(chart.artist)) &&
                (chart.notes?.total == null || other.notes?.total == null || chart.notes?.total == other.notes?.total)
        }
    }

    fun resolve(title: String, type: SongType, index: Int, level: String?, maxDx: Int? = null): ChartRecord? {
        val possible = titles[key(title, type, index)].orEmpty()
        return possible.singleOrNull() ?: possible.singleOrNull { it.level == level }
            ?: maxDx?.let { max -> possible.singleOrNull { it.notes?.total?.times(3) == max } }
    }

    fun chart(identity: ChartIdentity) = byIdentity[identity]
    private fun key(title: String, type: SongType, index: Int) = Triple(normalized(title), type, index)
}

private fun normalized(text: String) = Normalizer.normalize(text.trim(), Normalizer.Form.NFC)
private fun JSONArray.objects() = (0 until length()).asSequence().map { getJSONObject(it) }
private fun JSONArray.strings() = (0 until length()).map { getString(it) }

/** DXRating v1. Public IDs remain authoritative. Numeric IDs only adapt the existing navigation API. */
class DxCatalogParser(readings: String, legacy: String) {
    private val readingMap = JSONArray(readings).let { rows ->
        (0 until rows.length()).map { rows.getJSONArray(it) }.groupBy { normalized(it.getString(0)) }
    }
    val legacySongs = JSONObject(legacy).let { ids -> ids.keys().asSequence().associateWith { ids.getString(it) } }

    fun parse(json: String, region: Region): RegionalCatalog {
        require(region != Region.CN)
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") == 1)
        val versions = root.getJSONArray("versions").objects().mapIndexed { i, v ->
            MaimaiMajorVersion(100_001 + i, v.getString("version"), region)
        }.toList()
        val versionIds = versions.associate { it.name to it.id }
        val current = versionIds.getValue(region.game)
        val names = mutableMapOf<Int, String>()
        val aliases = mutableMapOf<String, MutableList<String>>()
        root.optJSONArray("aliases")?.objects()?.forEach {
            aliases.getOrPut(it.getString("song_id")) { mutableListOf() }.add(it.getString("name"))
        }
        val charts = mutableListOf<ChartRecord>()
        val seen = mutableSetOf<String>()
        val sheetIds = mutableSetOf<ChartIdentity>()
        val songs = root.getJSONArray("songs")
        for (song in songs.objects()) {
            val id = song.getString("id")
            require(SONG_ID.matches(id))
            val numericId = (id.hashCode() and 0x3fffffff) + 1_000_000
            require(names.put(numericId, id) == null)
            val title = song.getString("title")
            val artist = song.optString("artist")
            val readings = readingMap[normalized(title)].orEmpty()
            val reading = readings.singleOrNull { it.getString(1) == artist.trim() } ?: readings.singleOrNull()
            val extra = aliases.getOrPut(id) { mutableListOf() }
            reading?.optString(2)?.let { extra.add(it) }
            song.optJSONArray("searchAcronyms")?.strings()?.let(extra::addAll)
            val songVersion = song.getString("version")
            for (sheet in song.getJSONArray("sheets").objects()) {
                val type = when (sheet.getString("type")) {
                    "std" -> SongType.STANDARD
                    "dx" -> SongType.DX
                    else -> continue
                }
                if (region.server !in sheet.getJSONArray("serverIds").strings()) continue
                val diff = Difficulty.fromWireName(sheet.getString("difficulty")) ?: continue
                val sid = sheet.getString("id")
                require(SHEET_ID.matches(sid) && seen.add(sid))
                require(sheetIds.add(ChartIdentity(numericId, type, diff)))
                val override = sheet.optJSONObject("serverOverrides")?.optJSONObject(region.server)
                val version = override?.optString("version")?.takeIf { it.isNotBlank() } ?: sheet.getString("version")
                val history = sheet.optJSONObject("multiverInternalLevelValue")
                val level = override?.optString("level")?.takeIf { it.isNotBlank() } ?: sheet.getString("level")
                val constant = listOf(history?.optDouble(region.game), override?.optDouble("levelValue"),
                    sheet.optDouble("internalLevelValue")).filterNotNull().firstOrNull { it.isFinite() && it in 1.0..20.0 }
                val notes = sheet.optJSONObject("noteCounts")?.let { n ->
                    fun count(key: String) = n.optInt(key, -1).takeIf { it >= 0 }
                    ChartNotes(count("total"), count("tap"), count("hold"), count("slide"), count("touch"), count("break"))
                }
                charts += ChartRecord(
                    numericId, title, artist, song.optString("category"),
                    song.optInt("bpm").takeIf { it > 0 } ?: reading?.optInt(3)?.takeIf { it > 0 },
                    versionIds.getValue(songVersion), songVersion, versionIds.getValue(version), version,
                    type, diff, diff.levelIndex, level, constant, sheet.optString("noteDesigner"), notes,
                    isLocked = song.optBoolean("isLocked"), isDisabled = false, region = region,
                    publicSongId = id, publicSheetId = sid, artworkUrl = "https://shama.dxrating.net/images/cover/v3/$id.jpg",
                )
            }
        }
        require(charts.isNotEmpty())
        return RegionalCatalog(region, charts, versions.filter { it.id <= current },
            SongAliasCatalog.from(names.map { (id, name) -> SongAliasEntry(id, aliases[name].orEmpty()) }),
            root.getString("updatedAt"))
    }

    fun enrichChina(charts: List<ChartRecord>, versions: List<MaimaiMajorVersion>, aliases: SongAliasCatalog): RegionalCatalog {
        val extra = charts.distinctBy { it.songId }.mapNotNull { chart ->
            val rows = readingMap[normalized(chart.title)].orEmpty()
            val row = rows.singleOrNull { it.getString(1) == chart.artist.trim() } ?: rows.singleOrNull()
            row?.let { SongAliasEntry(chart.songId, listOf(it.optString(2))) }
        }
        return RegionalCatalog(Region.CN, charts, versions, SongAliasCatalog.from(aliases.entries + extra), "LXNS")
    }

    companion object {
        private val SONG_ID = Regex("dsng_[a-z0-9]{10}")
        private val SHEET_ID = Regex("dsht_[a-z0-9]{10}")
    }
}
