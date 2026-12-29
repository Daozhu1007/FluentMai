package dev.fluentmai.android.core.database

import androidx.room.Room
import androidx.room.RoomDatabase
import dev.fluentmai.android.core.model.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProfileMigrationTest {
    private fun row(id: String, song: Int?, title: String) = ScoreRecordEntity(
        id, song, title, "STANDARD", "MASTER", "12", 3, 99.6, 1212, "fc", null, "legacy", 100,
    )

    @Test fun migrationKeepsUnknownRecordsAndAllowsBothLinks() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "fm9.db"
        fun builder() = Room.databaseBuilder(context, FluentMaiDatabase::class.java, name)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        var db = builder().build()
        try {
            db.scoreRecordDao().insertAll(listOf(row("previous", 131, "Link"), row("unresolved", null, "Old")))
            val file = db.openHelper.writableDatabase
            file.execSQL("DROP INDEX index_score_records_songId_songType_levelIndex")
            file.execSQL("CREATE UNIQUE INDEX index_score_records_title_songType_levelIndex ON score_records(title,songType,levelIndex)")
            file.version = 8
            db.close()
            db = builder().addMigrations(FluentMaiDatabase.MIGRATION_8_9).build()
            db.scoreRecordDao().insertAll(listOf(row("cn:383:STANDARD:3", 383, "Link")))
            val records = db.scoreRecordDao().getAll()
            assertEquals(setOf("cn:131:STANDARD:3", "cn:383:STANDARD:3", "unresolved"), records.map { it.id }.toSet())
            assertEquals(2, records.count { it.title == "Link" })
            val dao = db.scoreRecordDao()
            assertEquals(0, dao.resolveLegacy("unresolved", "legacy", "Old", "STANDARD", 3, "cn:131:STANDARD:3", 131))
            assertEquals(1, dao.resolveLegacy("unresolved", "legacy", "Old", "STANDARD", 3, "cn:711:STANDARD:3", 711))
            assertEquals(3, dao.count())
            assertEquals("legacy", dao.getAll().single { it.songId == 711 }.sourceBatchId)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun profilesUseSeparateDatabasesForTheSameChart() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val players = listOf(PlayerProfile.Default, PlayerProfile("cn2", Region.CN, "2"), PlayerProfile("jp", Region.JP, "3"))
        val databases = players.map { Room.databaseBuilder(context, FluentMaiDatabase::class.java, it.databaseName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build() }
        try {
            assertEquals("fluentmai-phase0.db", players.first().databaseName)
            databases.forEachIndexed { i, db ->
                assertTrue(db.scoreRecordDao().getAll().isEmpty())
                db.scoreRecordDao().insertAll(listOf(row("same", 131, "Link").copy(achievement = 95.0 + i)))
            }
            databases.forEachIndexed { i, db -> assertEquals(95.0 + i, db.scoreRecordDao().getAll().single().achievement, .00001) }
        } finally {
            databases.forEach { it.close() }
            players.forEach { context.deleteDatabase(it.databaseName) }
        }
    }
}
