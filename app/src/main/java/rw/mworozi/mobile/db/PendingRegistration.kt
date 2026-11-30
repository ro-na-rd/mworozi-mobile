package rw.mworozi.mobile.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Outbox states. A registration moves PENDING -> SENDING -> SENT, or ends in FAILED or NEEDS_CHECK. */
object SyncStatus {
    /** Waiting to be sent (or to be retried after a network or server error). */
    const val PENDING = "PENDING"
    /** Being sent right now. */
    const val SENDING = "SENDING"
    /** The server accepted it. */
    const val SENT = "SENT"
    /** The server rejected it. The person must fix the data (or start again). */
    const val FAILED = "FAILED"
    /**
     * The result is unclear: the app was stopped mid-send, or the server says the person is already registered.
     * Check the portal before sending again, so the person is not registered twice.
     */
    const val NEEDS_CHECK = "NEEDS_CHECK"
}

@Entity(tableName = "pending_registrations")
data class PendingRegistration(
    @PrimaryKey val id: String,
    val displayName: String,
    val category: String,
    val role: String,
    /** The CreateRegistrationDto as JSON, exactly as it will be sent. */
    val payload: String,
    val status: String,
    val attempts: Int,
    val lastError: String?,
    val reference: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface PendingRegistrationDao {

    @Insert
    suspend fun insert(item: PendingRegistration)

    @Update
    suspend fun update(item: PendingRegistration)

    @Query("SELECT * FROM pending_registrations WHERE id = :id")
    suspend fun byId(id: String): PendingRegistration?

    @Query("SELECT * FROM pending_registrations WHERE status = :status ORDER BY createdAt")
    suspend fun withStatus(status: String): List<PendingRegistration>

    @Query("SELECT * FROM pending_registrations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PendingRegistration>>

    @Query("DELETE FROM pending_registrations WHERE id = :id")
    suspend fun delete(id: String)
}
