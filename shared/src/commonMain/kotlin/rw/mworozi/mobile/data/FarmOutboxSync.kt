package rw.mworozi.mobile.data

import io.ktor.client.plugins.ResponseException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewBatchDto
import rw.mworozi.mobile.net.NewRecordDto
import rw.mworozi.mobile.platform.currentTimestampMillis

class FarmOutboxSync(
    private val queue: OfflineFarmQueue,
    private val api: MworoziHttpApi,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    },
) {
    suspend fun syncPending(): Int {
        val pending = queue.pending()
        var sent = 0
        for (item in pending) {
            if (send(item)) sent += 1
        }
        return sent
    }

    private suspend fun send(item: QueuedFarmAction): Boolean {
        val attempts = item.attempts + 1
        val sending = item.copy(status = RegistrationQueueStatus.SENDING, attempts = attempts, updatedAt = currentTimestampMillis())
        queue.update(sending)
        var stateWritten = false
        try {
            try {
                when (item.type) {
                    FarmActionType.RECORD -> {
                        val payload = json.decodeFromString(NewRecordDto.serializer(), item.payload)
                        api.addRecord(item.farmId, payload)
                    }
                    FarmActionType.BATCH -> {
                        val payload = json.decodeFromString(NewBatchDto.serializer(), item.payload)
                        api.addBatch(item.farmId, payload)
                    }
                }
                queue.update(
                    sending.copy(
                        status = RegistrationQueueStatus.SENT,
                        lastError = null,
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                stateWritten = true
                return true
            } catch (e: ResponseException) {
                val code = e.response.status.value
                val status = when {
                    code == 401 -> RegistrationQueueStatus.PENDING
                    code in 400..499 -> RegistrationQueueStatus.FAILED
                    attempts >= MAX_ATTEMPTS -> RegistrationQueueStatus.FAILED
                    else -> RegistrationQueueStatus.PENDING
                }
                queue.update(
                    sending.copy(
                        status = status,
                        lastError = when {
                            code == 401 -> "Sign in before syncing this farm entry."
                            code in 400..499 -> e.message ?: "The server rejected this farm entry. Check its details."
                            attempts >= MAX_ATTEMPTS -> "Could not sync after $MAX_ATTEMPTS attempts."
                            else -> "Server temporarily unavailable. This farm entry will be retried."
                        },
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                stateWritten = true
            } catch (e: IOException) {
                queue.update(
                    sending.copy(
                        status = if (attempts >= MAX_ATTEMPTS) RegistrationQueueStatus.FAILED else RegistrationQueueStatus.PENDING,
                        lastError = if (attempts >= MAX_ATTEMPTS) {
                            "Could not sync after $MAX_ATTEMPTS attempts."
                        } else {
                            "Saved on this device. It will sync when a connection is available."
                        },
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                stateWritten = true
            } catch (e: SerializationException) {
                queue.update(
                    sending.copy(
                        status = RegistrationQueueStatus.FAILED,
                        lastError = "This saved farm entry could not be read. Remove it and enter it again.",
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                stateWritten = true
            }
        } finally {
            if (!stateWritten) {
                queue.update(
                    sending.copy(
                        status = RegistrationQueueStatus.PENDING,
                        lastError = "Sync stopped before a result was received. Retry when the app is open.",
                        updatedAt = currentTimestampMillis(),
                    ),
                )
            }
        }
        return false
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
    }
}
