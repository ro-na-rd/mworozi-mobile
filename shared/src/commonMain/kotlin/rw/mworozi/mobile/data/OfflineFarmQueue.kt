package rw.mworozi.mobile.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
enum class FarmActionType {
    RECORD,
    BATCH,
}

@Serializable
data class QueuedFarmAction(
    val id: String,
    val farmId: String,
    val farmName: String,
    val type: FarmActionType,
    val label: String,
    val payload: String,
    val status: RegistrationQueueStatus = RegistrationQueueStatus.PENDING,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

/** Persistent cross-platform outbox for farm records and batch placements. */
class OfflineFarmQueue(
    private val store: KeyValueStore,
    private val json: Json = Json { encodeDefaults = true },
) {
    private val mutex = Mutex()

    suspend fun enqueue(item: QueuedFarmAction) = mutex.withLock {
        val items = readItems()
        require(items.none { it.id == item.id }) { "A farm action with id ${item.id} is already queued." }
        writeItems(items + item)
    }

    suspend fun forFarm(farmId: String): List<QueuedFarmAction> = mutex.withLock {
        readItems().filter { it.farmId == farmId }.sortedByDescending { it.createdAt }
    }

    suspend fun pending(): List<QueuedFarmAction> = mutex.withLock {
        readItems()
            .filter { it.status == RegistrationQueueStatus.PENDING }
            .sortedBy { it.createdAt }
    }

    suspend fun update(item: QueuedFarmAction) = mutex.withLock {
        val items = readItems()
        require(items.any { it.id == item.id }) { "Farm action ${item.id} was not found." }
        writeItems(items.map { if (it.id == item.id) item else it })
    }

    private fun readItems(): List<QueuedFarmAction> =
        store.getString(STORAGE_KEY)?.let { json.decodeFromString(ListSerializer(QueuedFarmAction.serializer()), it) }
            .orEmpty()

    private fun writeItems(items: List<QueuedFarmAction>) {
        if (items.isEmpty()) {
            store.remove(STORAGE_KEY)
        } else {
            store.putString(STORAGE_KEY, json.encodeToString(ListSerializer(QueuedFarmAction.serializer()), items))
        }
    }

    private companion object {
        const val STORAGE_KEY = "mworozi.farm.outbox.v1"
    }
}
