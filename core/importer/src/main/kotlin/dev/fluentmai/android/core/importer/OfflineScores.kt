package dev.fluentmai.android.core.importer

import dev.fluentmai.android.core.model.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.Base64
import java.util.UUID

/** Page bytes never enter a retained object. Only normalized fields survive preview. */
data class ScorePage(
    val player: String? = null,
    val region: Region? = null,
    val records: List<ScoreRecord> = emptyList(),
    val difficulties: Set<Difficulty> = emptySet(),
    val skipped: Int = 0,
    val json: Boolean = false,
)

data class ImportPreview(
    val batch: ImportBatch,
    val changes: List<ScoreRecord>,
    val player: String?,
    val coverage: Set<Difficulty>,
    val needsConfirmation: Boolean,
    val partial: Boolean,
)

class OfflineScores(private val catalog: RegionalCatalog, private val legacy: Map<String, String>) {
    init { require(catalog.region != Region.CN) }

    private val oldKeys by lazy { catalog.charts.associateBy { Triple(it.publicSongId, it.songType, it.difficulty) } }

    fun parse(raw: String): ScorePage {
        val text = raw.trimStart('\uFEFF', ' ', '\t', '\n', '\r')
        return if (text.startsWith('[') || text.startsWith('{')) parseJson(text) else parseHtml(text)
    }

    private fun chartFor(entry: JSONObject): ChartRecord? {
        val key = entry.optString("sheetId")
        catalog.bySheet[key]?.let { return it }
        val identity = entry.optJSONObject("identity")
        val parts = key.split("__dxrt__")
        val song = identity?.optString("songId") ?: legacy[parts.first()]
        val type = identity?.optString("type") ?: parts.getOrNull(1)
        if (type !in listOf("dx", "std", "standard")) return null
        val diff = identity?.optString("difficulty") ?: parts.getOrNull(2) ?: return null
        return oldKeys[Triple(song, SongType.fromWireName(type), Difficulty.fromWireName(diff))]
    }

    private fun parseJson(text: String): ScorePage {
        val save = if (text.startsWith('{')) {
            val root = JSONObject(text)
            require(root.optString("format") == "dxrating-cloud-save-export")
            root.getJSONArray("saves").also { require(it.length() == 1) }.getJSONObject(0)
        } else null
        val list = save?.getJSONArray("records") ?: JSONArray(text)
        require(list.length() in 1..20000)
        val rows = (0 until list.length()).mapNotNull { index ->
            val entry = list.optJSONObject(index) ?: return@mapNotNull null
            val chart = chartFor(entry) ?: return@mapNotNull null
            val value = (entry.opt("achievementRate") as? Number)?.toDouble() ?: return@mapNotNull null
            record(chart, value, entry.optInt("dxScore", -1).takeIf { it >= 0 },
                entry.optString("comboFlag"), entry.optString("syncFlag"))
        }
        require(rows.isNotEmpty())
        return ScorePage(region = Region.entries.find { it.server == save?.optString("region") }, records = rows,
            difficulties = rows.mapTo(mutableSetOf()) { it.difficulty }, skipped = list.length() - rows.size, json = true)
    }

    private fun parseHtml(text: String): ScorePage {
        val (html, source) = OfflineArchive.extract(text)
        val doc = Jsoup.parse(html)
        val origins = listOfNotNull(source, doc.selectFirst("base[href]")?.attr("href"),
            doc.selectFirst("link[rel=canonical]")?.attr("href")) +
            doc.select("form[action*=musicDetail]").take(1).map { it.attr("action") }
        val regions = origins.mapNotNull { url ->
            when (runCatching { URI(url).host?.lowercase() }.getOrNull()) {
                "maimaidx.jp" -> Region.JP
                "maimaidx-eng.com" -> Region.INTL
                "maimai.wahlap.com" -> Region.CN
                else -> null
            }
        }.distinct()
        require(regions.size <= 1 && Region.CN !in regions)
        val player = doc.selectFirst(".name_block")?.text()?.take(48)?.takeIf(String::isNotBlank)
        val result = mutableListOf<ScoreRecord>()
        var skipped = 0
        val covered = mutableSetOf<Difficulty>()
        for (title in doc.select(".music_name_block")) {
            val card = title.closest("form") ?: title.closest("[class*=_score_back]") ?: continue
            val marker = card.selectFirst("[class*=_score_back]")?.className().orEmpty() + " " +
                card.className() + " " + card.selectFirst("img[src*=diff_]")?.attr("src")
            val difficulty = DIFF.find(marker)?.groupValues?.get(1)?.let(Difficulty::fromWireName)
                ?: card.selectFirst("input[name=diff]")?.attr("value")?.toIntOrNull()?.let(Difficulty::fromLevelIndex)
            if (difficulty == null) { skipped++; continue }
            covered += difficulty
            val blocks = card.select(".music_score_block").map { it.text().trim() }
            val score = blocks.firstOrNull { '%' in it } ?: continue
            val value = score.substringBefore('%').trim().toDoubleOrNull()
            val typeSignals = card.select(".music_kind_icon, .music_kind_icon img, img[src*=music_dx], img[src*=music_standard]")
                .joinToString { it.attr("src") + " " + it.attr("alt") }
            val type = if (Regex("""(?:music_|icon_|\b)dx(?:\.|\b)""", RegexOption.IGNORE_CASE).containsMatchIn(typeSignals)) SongType.DX else SongType.STANDARD
            val maximumDx = blocks.firstOrNull { '/' in it }?.substringAfter('/')?.trim()?.replace(",", "")?.toIntOrNull()
            val chart = catalog.resolve(title.text(), type, difficulty.levelIndex, card.selectFirst(".music_lv_block")?.text(), maximumDx)
            if (chart == null || value == null) { skipped++; continue }
            val flags = card.select("img[src*=music_icon_]").map { it.attr("src").substringAfterLast("music_icon_").substringBefore('.').lowercase() }
            val dx = blocks.firstOrNull { '/' in it }?.substringBefore('/')?.replace(",", "")?.trim()?.toIntOrNull()
            val row = record(chart, value, dx, flags.firstOrNull { it in COMBOS }, flags.firstOrNull { it in SYNCS })
            if (row == null) skipped++ else result += row
        }
        require(player != null || result.isNotEmpty() || covered.isNotEmpty())
        return ScorePage(player, regions.singleOrNull(), result, covered, skipped)
    }

    private fun record(c: ChartRecord, value: Double, dx: Int?, fc: String?, fs: String?): ScoreRecord? {
        if (!value.isFinite() || value !in 0.0..101.0 || (dx != null && dx < 0)) return null
        return ScoreRecord(requireNotNull(c.publicSheetId), c.songId, c.title, c.songType, c.difficulty, c.level,
            c.levelIndex, value, dx, fc?.lowercase()?.takeIf { it in COMBOS }, fs?.lowercase()?.takeIf { it in SYNCS }, "", 0L)
    }

    companion object {
        private val DIFF = Regex("(?:music_|diff_)(remaster|master|expert|advanced|basic)(?:[_. ]|$)", RegexOption.IGNORE_CASE)
        private val COMBOS = listOf("fc", "fcp", "ap", "app")
        private val SYNCS = listOf("sync", "fs", "fsp", "fsd", "fsdp")
        private fun merge(old: ScoreRecord, fresh: ScoreRecord) = old.copy(
            achievement = maxOf(old.achievement, fresh.achievement),
            dxScore = listOfNotNull(old.dxScore, fresh.dxScore).maxOrNull(),
            fc = listOfNotNull(old.fc, fresh.fc).maxByOrNull { COMBOS.indexOf(it) },
            fs = listOfNotNull(old.fs, fresh.fs).maxByOrNull { SYNCS.indexOf(it) },
        )

        fun preview(pages: List<ScorePage>, card: PlayerProfile, boundName: String?, existing: List<ScoreRecord>): ImportPreview {
            require(card.region != Region.CN && pages.isNotEmpty())
            require(pages.all { it.region == null || it.region == card.region }) { "region" }
            val names = pages.mapNotNull { it.player }.distinct()
            require(names.size <= 1) { "players" }
            val name = names.singleOrNull()
            val covered = pages.flatMap { it.difficulties }.toSet()
            val all = pages.flatMap { it.records }
            val byId = existing.associateBy { it.id }
            val batch = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val changes = all.groupBy { it.id }.mapNotNull { (id, duplicates) ->
                val previous = byId[id]
                val fresh = duplicates.reduce(::merge)
                val best = previous?.let { merge(it, fresh) } ?: fresh
                if (previous == best) null else best.copy(sourceBatchId = batch, importedAt = now)
            }
            val new = changes.count { it.id !in byId }
            val skipped = pages.sumOf { it.skipped }
            val partial = covered.size != 5 || skipped > 0 || pages.any { it.json }
            val source = card.region.server + if (partial) ":partial" else ":pages"
            return ImportPreview(ImportBatch(batch, source, now, all.size + skipped, new, changes.size - new,
                all.size - changes.size, 0, skipped), changes, name, covered,
                pages.any { it.region == null || it.player == null } || (boundName != null && name != boundName), partial)
        }
    }
}

/** Chrome MHTML. Read only the root HTML part, never execute markup or resolve embedded resources. */
internal object OfflineArchive {
    private val BOUNDARY = Regex("boundary\\s*=\\s*\"?([^\";\\s]+)", RegexOption.IGNORE_CASE)
    private val BREAK = Regex("\\r?\\n\\r?\\n")
    private fun header(text: String, key: String) = text.lineSequence()
        .firstOrNull { it.startsWith("$key:", true) }?.substringAfter(':')?.trim()

    fun extract(raw: String): Pair<String, String?> {
        val head = raw.take(16384).split(BREAK, limit = 2).first()
        if (!head.contains("multipart/related", true) || raw.trimStart().startsWith("<")) return raw to null
        val delimiter = "--" + requireNotNull(BOUNDARY.find(head)).groupValues[1]
        val start = raw.indexOf(delimiter, head.length)
        require(start >= 0)
        val end = raw.indexOf("\n$delimiter", start + delimiter.length)
        require(end > start)
        val (fields, data) = raw.substring(start + delimiter.length, end).trimStart().split(BREAK, limit = 2)
        require(header(fields, "Content-Type")?.startsWith("text/html", true) == true)
        val html = when (header(fields, "Content-Transfer-Encoding")?.lowercase()) {
            "base64" -> Base64.getMimeDecoder().decode(data).toString(Charsets.UTF_8)
            "quoted-printable" -> {
                val bytes = data.replace("=\r\n", "").replace("=\n", "").toByteArray()
                val out = ByteArrayOutputStream()
                var i = 0
                while (i < bytes.size) {
                    if (bytes[i].toInt() == 61 && i + 2 < bytes.size) {
                        out.write(String(bytes, i + 1, 2).toInt(16))
                        i += 3
                    } else out.write(bytes[i++].toInt())
                }
                out.toString("UTF-8")
            }
            else -> data
        }
        return html to (header(head, "Snapshot-Content-Location") ?: header(fields, "Content-Location"))
    }
}
