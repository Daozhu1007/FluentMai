package dev.fluentmai.android.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ScoreRecordDao {
    @Query("SELECT id FROM score_records WHERE id IN (:ids)")
    suspend fun findIds(ids: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<ScoreRecordEntity>)

    @Query("UPDATE OR IGNORE score_records SET id=:newId, songId=:songId WHERE id=:oldId AND songId IS NULL AND sourceBatchId=:batch AND title=:title AND songType=:type AND levelIndex=:levelIndex")
    suspend fun resolveLegacy(oldId: String, batch: String, title: String, type: String, levelIndex: Int, newId: String, songId: Int): Int

    @Query("DELETE FROM score_records WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM score_records")
    suspend fun count(): Int

    @Query("SELECT * FROM score_records ORDER BY title COLLATE NOCASE ASC, levelIndex ASC")
    suspend fun getAll(): List<ScoreRecordEntity>
}
