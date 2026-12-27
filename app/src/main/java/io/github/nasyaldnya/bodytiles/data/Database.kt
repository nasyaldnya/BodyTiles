package io.github.nasyaldnya.bodytiles.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "designs")
data class DesignRow(@PrimaryKey val id: String, val json: String, val updatedAt: Long)

/** An installed widget owns a full copy of its design, so editing one never changes another. */
@Entity(tableName = "instances")
data class InstanceRow(@PrimaryKey val widgetId: Int, val json: String)

@Entity(tableName = "readings")
data class ReadingRow(@PrimaryKey val metricId: String, val json: String)

@Entity(tableName = "sources")
data class SourceRow(
    @PrimaryKey val source: String,
    val lastSuccess: Long,
    /** Watch sync time seen by the last successful fetch. */
    val seenSync: Long?,
    val day: String,
    val failed: Boolean = false,
)

/** One card on the in-app dashboard: either a metric drawn automatically, or one of the user's designs. */
@Entity(tableName = "cards")
data class CardRow(@PrimaryKey val id: String, val position: Int, val size: String, val metricId: String?, val designJson: String?)

@Entity(tableName = "drafts")
data class DraftRow(@PrimaryKey val target: String, val json: String)

@Dao
interface AppDao {
    @Query("SELECT * FROM designs ORDER BY updatedAt DESC") fun designs(): Flow<List<DesignRow>>
    @Query("SELECT * FROM designs WHERE id = :id") suspend fun design(id: String): DesignRow?
    @Upsert suspend fun saveDesign(row: DesignRow)
    @Query("DELETE FROM designs WHERE id = :id") suspend fun deleteDesign(id: String)

    @Query("DELETE FROM designs") suspend fun clearDesigns()
    @Query("DELETE FROM drafts") suspend fun clearDrafts()

    @Query("SELECT * FROM instances") suspend fun instanceList(): List<InstanceRow>
    @Query("SELECT * FROM instances WHERE widgetId = :id") suspend fun instance(id: Int): InstanceRow?
    @Upsert suspend fun saveInstance(row: InstanceRow)
    /** Returns -1 when the widget already has a design. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addInstance(row: InstanceRow): Long
    @Query("DELETE FROM instances WHERE widgetId IN (:ids)") suspend fun deleteInstances(ids: List<Int>)

    @Query("SELECT * FROM readings") fun readings(): Flow<List<ReadingRow>>
    @Query("SELECT * FROM readings") suspend fun readingList(): List<ReadingRow>
    @Upsert suspend fun saveReadings(rows: List<ReadingRow>)
    @Query("DELETE FROM readings WHERE metricId IN (:ids)") suspend fun deleteReadings(ids: List<String>)
    @Query("DELETE FROM readings") suspend fun clearReadings()

    @Query("DELETE FROM readings WHERE metricId LIKE 'detail.%' AND metricId NOT IN (:keep)") suspend fun pruneDetails(keep: List<String>)

    @Query("SELECT * FROM sources") suspend fun sources(): List<SourceRow>
    @Upsert suspend fun saveSource(row: SourceRow)
    @Query("DELETE FROM sources WHERE source = :source") suspend fun deleteSource(source: String)
    @Query("DELETE FROM sources") suspend fun clearSources()

    @Query("SELECT * FROM cards ORDER BY position") fun cards(): Flow<List<CardRow>>
    @Query("SELECT * FROM cards ORDER BY position") suspend fun cardList(): List<CardRow>
    @Upsert suspend fun saveCards(rows: List<CardRow>)
    @Query("DELETE FROM cards") suspend fun clearCards()

    @Transaction
    suspend fun replaceCards(rows: List<CardRow>) {
        clearCards()
        saveCards(rows)
    }

    @Transaction
    suspend fun replaceReadings(gone: List<String>, rows: List<ReadingRow>) {
        deleteReadings(gone)
        saveReadings(rows)
    }

    @Transaction
    suspend fun clearMeasurements() {
        clearReadings()
        clearSources()
    }

    @Query("SELECT * FROM drafts WHERE target = :target") suspend fun draft(target: String): DraftRow?
    @Upsert suspend fun saveDraft(row: DraftRow)
    @Query("DELETE FROM drafts WHERE target = :target") suspend fun deleteDraft(target: String)
}

@Database(
    entities = [DesignRow::class, InstanceRow::class, ReadingRow::class, SourceRow::class, CardRow::class, DraftRow::class],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}
