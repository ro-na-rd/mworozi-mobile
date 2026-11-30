package rw.mworozi.mobile.data

import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.net.AddRegistrationDto
import rw.mworozi.mobile.net.CreateRegistrationDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.PersonalDetailsDto
import rw.mworozi.mobile.net.QueuedRegistration
import rw.mworozi.mobile.net.SiteDto
import rw.mworozi.mobile.platform.currentTimestampMillis

data class OutboxSyncSummary(val sent: Int, val waiting: Int, val failed: Int, val needsCheck: Int)

/** Sends saved registrations with the same retry and duplicate-protection states on both platforms. */
class RegistrationOutboxSync(
    private val queue: OfflineRegistrationQueue,
    private val api: MworoziHttpApi,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    },
) {
    suspend fun syncPending(): OutboxSyncSummary {
        val initial = queue.pending()
        for (item in initial) send(item)
        val latest = queue.all()
        return OutboxSyncSummary(
            sent = latest.count { it.status == RegistrationQueueStatus.SENT },
            waiting = latest.count { it.status == RegistrationQueueStatus.PENDING },
            failed = latest.count { it.status == RegistrationQueueStatus.FAILED },
            needsCheck = latest.count { it.status == RegistrationQueueStatus.NEEDS_CHECK },
        )
    }

    private suspend fun send(item: QueuedRegistrationItem) {
        val attempts = item.attempts + 1
        val sending = item.copy(status = RegistrationQueueStatus.SENDING, attempts = attempts, updatedAt = currentTimestampMillis())
        queue.update(sending)
        var terminalStateWritten = false
        try {
            try {
                val queued = json.decodeFromString(QueuedRegistration.serializer(), item.payload)
                val sites = queued.sites.map { site ->
                    val villageId = site.villageId ?: api.locate(site.latitude, site.longitude).path
                        ?.lastOrNull()
                        ?.id
                        ?: throw IllegalStateException("No village was found for ${site.name}. Select a village and try again.")
                    SiteDto(
                        name = site.name,
                        villageId = villageId,
                        upi = site.upi,
                        latitude = site.latitude,
                        longitude = site.longitude,
                        answers = site.answers,
                    )
                }
                val result = if (queued.addToAccount) {
                    val person = queued.person
                    api.addRegistration(
                        AddRegistrationDto(
                            category = queued.category,
                            role = queued.role,
                            person = person.nationalId?.let {
                                PersonalDetailsDto(
                                    nationalId = person.nationalId,
                                    gender = person.gender,
                                    dateOfBirth = person.dateOfBirth,
                                    educationLevel = person.educationLevel,
                                    hasDisability = person.hasDisability,
                                )
                            },
                            membership = queued.membership,
                            sites = sites,
                            dataManagers = queued.dataManagers,
                            declaration = queued.declaration,
                        ),
                    )
                } else {
                    api.createRegistration(
                        CreateRegistrationDto(
                            category = queued.category,
                            role = queued.role,
                            person = queued.person,
                            membership = queued.membership,
                            sites = sites,
                            dataManagers = queued.dataManagers,
                            declaration = queued.declaration,
                            language = queued.language,
                        ),
                    )
                }
                queue.update(
                    sending.copy(
                        status = RegistrationQueueStatus.SENT,
                        reference = result.reference,
                        lastError = null,
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                terminalStateWritten = true
            } catch (e: ResponseException) {
                val code = e.response.status.value
                // The server's own reasons; Ktor's message also ends with the body (…Text: "{…}"), if it was read already.
                val reasons = if (code in 400..499 && code != 401) {
                    serverReasons(runCatching { e.response.bodyAsText() }.getOrNull())
                        ?: serverReasons(e.message?.substringAfter("Text: \"", "")?.removeSuffix("\""))
                } else {
                    null
                }
                val state = when {
                    code == 401 -> RegistrationQueueStatus.PENDING
                    code == 409 -> RegistrationQueueStatus.NEEDS_CHECK
                    code in 400..499 -> RegistrationQueueStatus.FAILED
                    attempts >= MAX_ATTEMPTS -> RegistrationQueueStatus.FAILED
                    else -> RegistrationQueueStatus.PENDING
                }
                queue.update(
                    sending.copy(
                        status = state,
                        lastError = when {
                            code == 401 -> "Sign in before sending this registration."
                            code == 409 -> reasons ?: "The server reports a possible duplicate. Check the portal before retrying."
                            code in 400..499 -> reasons ?: "The server rejected the registration (error $code). Check its details."
                            attempts >= MAX_ATTEMPTS -> "Could not send after $MAX_ATTEMPTS attempts."
                            else -> "Server temporarily unavailable. This registration will be retried."
                        },
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                terminalStateWritten = true
            } catch (e: IOException) {
                queue.update(
                    sending.copy(
                        status = if (attempts >= MAX_ATTEMPTS) RegistrationQueueStatus.FAILED else RegistrationQueueStatus.PENDING,
                        lastError = if (attempts >= MAX_ATTEMPTS) {
                            "Could not send after $MAX_ATTEMPTS attempts."
                        } else {
                            "Saved on this device. It will be sent when the connection is available."
                        },
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                terminalStateWritten = true
            } catch (e: IllegalStateException) {
                queue.update(
                    sending.copy(
                        status = RegistrationQueueStatus.FAILED,
                        lastError = e.message ?: "A farm site needs a valid village before it can be sent.",
                        updatedAt = currentTimestampMillis(),
                    ),
                )
                terminalStateWritten = true
            }
        } finally {
            if (!terminalStateWritten) {
                queue.update(
                    sending.copy(
                        status = RegistrationQueueStatus.PENDING,
                        lastError = "Sending stopped before a result was received. Retry after checking the portal.",
                        updatedAt = currentTimestampMillis(),
                    ),
                )
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 10

        /**
         * The server's reasons, one per line, as the form names the fields (as Android's outbox does):
         * "person.phone: …" becomes "Phone: …", "sites[0].villageId: …" becomes "Farm 1 · Village: …".
         */
        fun serverReasons(body: String?): String? = try {
            val lines = when (val message = (Json.parseToJsonElement(body.orEmpty()) as? JsonObject)?.get("message")) {
                is JsonArray -> message.mapNotNull { (it as? JsonPrimitive)?.content }
                is JsonPrimitive -> listOf(message.content)
                else -> emptyList()
            }
            lines.map { line ->
                val field = line.substringBefore(": ", "")
                val text = line.substringAfter(": ", line)
                if (field.isBlank() || field.contains(' ')) line else "${humanField(field)}: $text"
            }.filter { it.isNotBlank() }.joinToString("\n").ifBlank { null }
        } catch (e: Exception) {
            null
        }

        fun humanField(field: String): String {
            Regex("sites\\[(\\d+)\\]\\.(.+)").find(field)?.let {
                return "Farm ${it.groupValues[1].toInt() + 1} · ${humanField(it.groupValues[2])}"
            }
            return when (field.substringAfterLast('.')) {
                "phone" -> "Phone"
                "email" -> "Email"
                "nationalId" -> "National ID"
                "password" -> "Password"
                "firstName" -> "Given name"
                "lastName" -> "Family name"
                "villageId" -> "Village"
                "latitude", "longitude" -> "GPS point"
                "tin" -> "TIN"
                "association" -> "Association"
                "associationMemberId" -> "Member ID"
                "dateOfBirth" -> "Date of birth"
                "educationLevel" -> "Education level"
                "hasDisability" -> "Disability question"
                "gender" -> "Gender"
                else -> field
            }
        }
    }
}
