package rw.mworozi.mobile.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A daily record waiting in the outbox. Same states as a registration (see SyncStatus). */
@Entity(tableName = "pending_records")
data class PendingRecord(
    @PrimaryKey val id: String,
    val farmId: String,
    val farmName: String,
    /** The API's record type, e.g. MORTALITY. */
    val type: String,
    val recordedOn: String,
    /** What the person sees in the list, e.g. "Deaths: 3". */
    val summary: String,
    /** The NewRecordDto as JSON, exactly as it will be sent. */
    val payload: String,
    val status: String,
    val attempts: Int,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Last good answer from the server, kept so the farm list works offline. JSON, keyed by what it is. */
@Entity(tableName = "local_cache")
data class CacheEntry(
    @PrimaryKey val cacheKey: String,
    val json: String,
    val updatedAt: Long,
)

@Dao
interface PendingRecordDao {

    @Insert
    suspend fun insert(item: PendingRecord)

    @Update
    suspend fun update(item: PendingRecord)

    @Query("SELECT * FROM pending_records WHERE id = :id")
    suspend fun byId(id: String): PendingRecord?

    @Query("SELECT * FROM pending_records WHERE status = :status ORDER BY createdAt")
    suspend fun withStatus(status: String): List<PendingRecord>

    @Query("SELECT * FROM pending_records WHERE farmId = :farmId ORDER BY createdAt DESC")
    fun observeForFarm(farmId: String): Flow<List<PendingRecord>>
}

@Dao
interface CacheDao {

    @Query("SELECT * FROM local_cache WHERE cacheKey = :key")
    suspend fun get(key: String): CacheEntry?

    /** Forgets every saved page, when the person signs out. */
    @Query("DELETE FROM local_cache")
    suspend fun clear()

    @Upsert
    suspend fun put(entry: CacheEntry)
}

/** A batch (a placement of chicks) waiting in the outbox. Sent like a record, when there is a connection. */
@Entity(tableName = "pending_batches")
data class PendingBatch(
    @PrimaryKey val id: String,
    val farmId: String,
    val farmName: String,
    /** What the list shows, e.g. "House 2 · 500 chicks". */
    val label: String,
    /** The NewBatchDto as JSON, exactly as it will be sent. */
    val payload: String,
    val status: String,
    val attempts: Int,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface PendingBatchDao {

    @Insert
    suspend fun insert(item: PendingBatch)

    @Update
    suspend fun update(item: PendingBatch)

    @Query("SELECT * FROM pending_batches WHERE id = :id")
    suspend fun byId(id: String): PendingBatch?

    @Query("SELECT * FROM pending_batches WHERE status = :status ORDER BY createdAt")
    suspend fun withStatus(status: String): List<PendingBatch>

    @Query("SELECT * FROM pending_batches WHERE farmId = :farmId ORDER BY createdAt DESC")
    fun observeForFarm(farmId: String): Flow<List<PendingBatch>>
}
