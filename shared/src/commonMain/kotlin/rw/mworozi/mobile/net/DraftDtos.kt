package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Registrations saved to finish later on the server. The `data` is the web's own shape (features/onboarding/types.ts),
// so a draft saved on the phone opens on the web, and the other way round.

/** Body of PUT /registration-drafts. The email and password are sent only by a new person's first save. */
@Serializable
data class SaveDraftDto(
    val data: JsonObject,
    val email: String? = null,
    val password: String? = null,
)

/** Body of POST /registration-drafts/open. */
@Serializable
data class OpenDraftDto(
    val email: String,
    val password: String,
)
