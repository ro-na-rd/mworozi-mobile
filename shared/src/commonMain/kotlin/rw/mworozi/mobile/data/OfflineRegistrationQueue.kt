package rw.mworozi.mobile.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
enum class RegistrationQueueStatus {
    PENDING,
    SENDING,
    SENT,
    FAILED,
    NEEDS_CHECK,
}

@Serializable
data class QueuedRegistrationItem(
    val id: String,
    val displayName: String,
    val category: String,
    val role: String,
    val payload: String,
    val status: RegistrationQueueStatus = RegistrationQueueStatus.PENDING,
    val attempts: Int = 0,
    val lastError: String? = null,
    val reference: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

/** Persistent, platform-neutral outbox for registration payloads. */
class OfflineRegistrationQueue(
    private val store: KeyValueStore,
    private val json: Json = Json { encodeDefaults = true },
) {
    private val mutex = Mutex()

    suspend fun enqueue(item: QueuedRegistrationItem) = mutex.withLock {
        val items = readItems()
        require(items.none { it.id == item.id }) { "A registration with id ${item.id} is already queued." }
        writeItems(items + item)
    }

    suspend fun all(): List<QueuedRegistrationItem> = mutex.withLock {
        readItems().sortedByDescending { it.createdAt }
    }

    suspend fun pending(): List<QueuedRegistrationItem> = mutex.withLock {
        readItems()
            .filter { it.status == RegistrationQueueStatus.PENDING }
            .sortedBy { it.createdAt }
    }

    suspend fun update(item: QueuedRegistrationItem) = mutex.withLock {
        val items = readItems()
        require(items.any { it.id == item.id }) { "Queued registration ${item.id} was not found." }
        writeItems(items.map { if (it.id == item.id) item else it })
    }

    /** Takes a registration out of the outbox (one the server refused while the person waited, to correct it). */
    suspend fun remove(id: String) = mutex.withLock {
        writeItems(readItems().filterNot { it.id == id })
    }

    private fun readItems(): List<QueuedRegistrationItem> =
        store.getString(STORAGE_KEY)?.let { json.decodeFromString(ListSerializer(QueuedRegistrationItem.serializer()), it) }
            .orEmpty()

    private fun writeItems(items: List<QueuedRegistrationItem>) {
        if (items.isEmpty()) {
            store.remove(STORAGE_KEY)
        } else {
            store.putString(STORAGE_KEY, json.encodeToString(ListSerializer(QueuedRegistrationItem.serializer()), items))
        }
    }

    private companion object {
        const val STORAGE_KEY = "mworozi.registration.outbox.v1"
    }
}
