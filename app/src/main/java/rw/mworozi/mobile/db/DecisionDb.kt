package rw.mworozi.mobile.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** An approval or rejection made on this phone, waiting to be sent. Same states as a registration (see SyncStatus). */
@Entity(tableName = "pending_decisions")
data class PendingDecision(
    @PrimaryKey val id: String,
    /** The registration, e.g. REG-000123. */
    val reference: String,
    /** A farm added after approval; null when the decision is on the registration itself. */
    val siteId: String?,
    /** APPROVE or REJECT. */
    val action: String,
    /** What the list shows, e.g. "Approve · Aline Mukamana". */
    val label: String,
    /** Why, for a rejection (the farmer reads it). */
    val note: String?,
    val status: String,
    val attempts: Int,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

object DecisionAction {
    const val APPROVE = "APPROVE"
    const val REJECT = "REJECT"
}

@Dao
interface PendingDecisionDao {

    @Insert
    suspend fun insert(item: PendingDecision)

    @Update
    suspend fun update(item: PendingDecision)

    @Query("SELECT * FROM pending_decisions WHERE id = :id")
    suspend fun byId(id: String): PendingDecision?

    @Query("SELECT * FROM pending_decisions WHERE status = :status ORDER BY createdAt")
    suspend fun withStatus(status: String): List<PendingDecision>

    @Query("SELECT * FROM pending_decisions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PendingDecision>>

    /** Decisions on this target that are not finished yet. A target is a registration, or one farm of it. */
    @Query(
        "SELECT COUNT(*) FROM pending_decisions WHERE reference = :reference AND siteId IS :siteId " +
            "AND status IN ('PENDING', 'SENDING', 'NEEDS_CHECK')",
    )
    suspend fun openCount(reference: String, siteId: String?): Int

    // NEEDS_CHECK too: the person checked the registration, so the decision no longer blocks it.
    @Query("DELETE FROM pending_decisions WHERE id = :id AND status IN ('FAILED', 'SENT', 'NEEDS_CHECK')")
    suspend fun deleteFinished(id: String)
}
