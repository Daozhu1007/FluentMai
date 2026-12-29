package dev.fluentmai.android.core.importer

import dev.fluentmai.android.core.model.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class RegionalImportTest {
    companion object {
        private fun asset(name: String) = checkNotNull(RegionalImportTest::class.java.getResourceAsStream("/$name.json"))
            .bufferedReader().use { it.readText() }
        val parser by lazy { DxCatalogParser(asset("song_readings"), asset("dx_legacy")) }
        val jp by lazy { parser.parse(asset("dxdata_v1"), Region.JP) }
        val intl by lazy { parser.parse(asset("dxdata_v1"), Region.INTL) }
        val reader by lazy { OfflineScores(jp, parser.legacySongs) }
        val card = PlayerProfile("test-jp", Region.JP, "Test")
    }

    @Test fun shippedCatalogsHaveDistinctIdentitiesAndCoverage() {
        assertEquals(6096, intl.bySheet.size)
        assertEquals(6557, jp.bySheet.size)
        for (catalog in listOf(intl, jp)) {
            assertEquals(catalog.charts.size, catalog.bySheet.size)
            assertTrue(catalog.charts.count { it.levelValue != null } >= catalog.charts.size * .95)
            val links = catalog.charts.filter { it.title == "Link" && it.levelIndex == 3 }
            assertTrue(links.distinctBy { it.publicSongId }.size >= 2)
            assertTrue(catalog.charts.all { it.region == catalog.region })
        }
        assertTrue(jp.bySheet.keys.any { it !in intl.bySheet })
    }

    @Test fun repeatedJsonIsIdempotentAndDoesNotLowerPreviousBest() {
        val id = jp.bySheet.keys.first()
        val data = """[{"sheetId":"$id","achievementRate":99.71,"comboFlag":"fc"},{"sheetId":"$id","achievementRate":99.91},{"sheetId":"none"}]"""
        val page = reader.parse(data)
        assertEquals(1, page.skipped)
        val preview = OfflineScores.preview(listOf(page), card, null, emptyList())
        assertTrue(preview.partial)
        assertTrue(preview.needsConfirmation)
        val best = preview.changes.single()
        assertEquals(99.91, best.achievement, .00001)
        assertEquals("fc", best.fc)
        assertTrue(OfflineScores.preview(listOf(page), card, null, listOf(best)).changes.isEmpty())
        val old = best.copy(achievement = 100.8, fc = "app")
        assertTrue(OfflineScores.preview(listOf(page), card, null, listOf(old)).changes.isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            OfflineScores.preview(listOf(page.copy(region = Region.INTL)), card, null, emptyList())
        }
    }

    @Test fun htmlAndSavedArchiveProduceTheSamePartialImport() {
        val chart = jp.charts.first { it.songType == SongType.DX && it.levelIndex == 3 && it.title.all(Char::isLetter) }
        val html = """<base href="https://maimaidx.jp/maimai-mobile/"><div class=name_block>Test</div>
            <form><div class=music_master_score_back><div class=music_name_block>${chart.title}</div>
            <img src="music_dx.png"><div class=music_score_block>100.5000%</div>
            <img src="music_icon_ap.png"></div></form>"""
        val page = reader.parse(html)
        val archive = "MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=\"test\"\r\n\r\n--test\r\n" +
            "Content-Type: text/html\r\nContent-Transfer-Encoding: base64\r\n\r\n" +
            Base64.getEncoder().encodeToString(html.toByteArray()) + "\r\n--test--\r\n"
        assertEquals(page, reader.parse(archive))
        assertEquals(Region.JP, page.region)
        assertEquals(chart.publicSheetId, page.records.single().id)
        assertEquals("ap", page.records.single().fc)
        assertTrue(OfflineScores.preview(listOf(page), card, "Other", emptyList()).needsConfirmation)
        assertThrows(IllegalArgumentException::class.java) {
            OfflineScores.preview(listOf(page, page.copy(player = "Other")), card, null, emptyList())
        }
    }

    @Test fun chineseLinksHaveTheSameLevelButDifferentMaxDx() {
        val raw = javaClass.getResourceAsStream("/lxns_song_list_fallback.json")!!.bufferedReader().use { it.readText() }
        val catalog = MaimaiSongCatalog.fromLxnsSongListJson(raw)
        val parser = WahlapFixtureParser(catalog)
        fun fixture(max: String) = """<form action="https://maimai.wahlap.com/maimai-mobile/record/musicDetail/">
            <div class="music_lv_block">12</div><div class="music_name_block">Link</div>
            <div class="music_score_block w_112 t_r f_l f_12">99.1000%</div>
            <div class="music_score_block w_190 t_r f_l f_12">802 / $max</div></form>"""
        val rows = parser.parse(fixture("924") + fixture("1,839") + fixture(""), Difficulty.MASTER)
        assertEquals(listOf(131, 383, null), rows.map { it.songId })
        assertTrue(rows.last().ambiguousIdentity)
        assertTrue(ScoreRecordValidator().validate(rows.last()) is ValidationOutcome.Invalid)
    }

    @Test fun damagedOrUnrelatedFilesFailClosed() {
        for (input in listOf("[", "{}", "[]", "https://maimaidx.jp", "<h1>error</h1>", "MIME-Version: 1.0")) {
            assertTrue(runCatching { reader.parse(input) }.isFailure)
        }
    }
}
