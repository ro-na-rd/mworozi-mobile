package rw.mworozi.mobile.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OfflineRegistrationQueueTest {

    @Test
    fun queuesAndReloadsRegistrationsAcrossQueueInstances() {
        val store = MemoryKeyValueStore()
        val firstQueue = OfflineRegistrationQueue(store)
        val item = QueuedRegistrationItem(
            id = "registration-1",
            displayName = "Aline Farmer",
            category = "poultry",
            role = "farmer",
            payload = """{"offline":true}""",
            createdAt = 10L,
        )

        kotlinx.coroutines.runBlocking { firstQueue.enqueue(item) }
        val secondQueue = OfflineRegistrationQueue(store)

        kotlinx.coroutines.runBlocking {
            assertEquals(listOf(item), secondQueue.all())
            assertEquals(listOf(item), secondQueue.pending())
        }
    }

    @Test
    fun refusesDuplicateIdsInsteadOfReplacingSavedData() {
        val queue = OfflineRegistrationQueue(MemoryKeyValueStore())
        val item = QueuedRegistrationItem("same-id", "Name", "poultry", "farmer", "{}", createdAt = 1L)

        kotlinx.coroutines.runBlocking {
            queue.enqueue(item)
            assertFailsWith<IllegalArgumentException> { queue.enqueue(item) }
            assertEquals(listOf(item), queue.all())
        }
    }

    @Test
    fun removesOnlyTheRefusedRegistration() {
        val queue = OfflineRegistrationQueue(MemoryKeyValueStore())
        val refused = QueuedRegistrationItem("refused", "Name", "piggery", "farmer", "{}", createdAt = 1L)
        val kept = QueuedRegistrationItem("kept", "Other", "piggery", "farmer", "{}", createdAt = 2L)

        kotlinx.coroutines.runBlocking {
            queue.enqueue(refused)
            queue.enqueue(kept)
            queue.remove("refused")
            assertEquals(listOf(kept), queue.all())
        }
    }

    @Test
    fun farmQueueKeepsPendingActionsSeparateByFarm() {
        val store = MemoryKeyValueStore()
        val queue = OfflineFarmQueue(store)
        val action = QueuedFarmAction(
            id = "record-1",
            farmId = "farm-1",
            farmName = "Green Farm",
            type = FarmActionType.RECORD,
            label = "Deaths: 2",
            payload = """{"type":"MORTALITY"}""",
            createdAt = 5L,
        )

        kotlinx.coroutines.runBlocking {
            queue.enqueue(action)
            assertEquals(listOf(action), queue.forFarm("farm-1"))
            assertEquals(emptyList(), queue.forFarm("farm-2"))
            assertEquals(listOf(action), queue.pending())
        }
    }

    private class MemoryKeyValueStore : KeyValueStore {
        private val values = mutableMapOf<String, String>()

        override fun getString(key: String): String? = values[key]
        override fun putString(key: String, value: String) {
            values[key] = value
        }
        override fun remove(key: String) {
            values.remove(key)
        }
    }
}
