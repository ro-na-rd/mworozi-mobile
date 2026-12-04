package rw.mworozi.mobile.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.OpenDraftDto
import rw.mworozi.mobile.net.SaveDraftDto

/** Server-backed registration drafts shared by Android and iOS. */
class RegistrationDraftRepository(
    private val api: MworoziHttpApi,
    private val json: Json,
) {
    suspend fun save(data: JsonObject, email: String, password: String) {
        api.saveDraft(SaveDraftDto(data = data, email = email.trim(), password = password))
    }

    suspend fun open(email: String, password: String): JsonObject? =
        parseRegistrationDraftBody(api.openDraft(OpenDraftDto(email.trim(), password)).body, json)
}

internal fun parseRegistrationDraftBody(body: String, json: Json): JsonObject? {
    if (body.isBlank() || body.trim() == "\"\"") return null
    val root = json.parseToJsonElement(body).jsonObject
    return root["data"]?.jsonObject
}
