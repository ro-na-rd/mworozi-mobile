package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Sign-in, farms and daily records, as the live API documents them (GET /docs-json).

@Serializable
data class SignInDto(
    /** The account's email. The mobile number works only for an account without an email. */
    val identifier: String,
    val password: String,
)

/** The 202 answer to sign-in: a second step (a code by email or from the authenticator app). */
@Serializable
data class TwoStepDto(
    val token: String = "",
    /** EMAIL or AUTHENTICATOR. */
    val method: String = "",
)

@Serializable
data class VerifySignInDto(
    val token: String,
    val code: String,
)

/** Asks for a 6-digit reset code by email. The same answer whether or not the account exists. */
@Serializable
data class ForgotPasswordDto(val identifier: String)

/** Sets a new password with the code from the email. */
@Serializable
data class ResetPasswordDto(
    val identifier: String,
    val code: String,
    val newPassword: String,
)

@Serializable
data class AuthUserDto(
    val id: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String? = null,
    val phone: String? = null,
)

@Serializable
data class FarmDto(
    val id: String = "",
    val code: String? = null,
    val name: String = "",
    /** poultry, piggery or apiculture. */
    val category: String? = null,
    val role: String? = null,
    /** True when the registration and the farm are approved: the farm can keep records. */
    val approved: Boolean = false,
    /** PENDING, APPROVED or REJECTED. */
    val status: String? = null,
    val decisionNote: String? = null,
    val production: String? = null,
    val association: String? = null,
)

@Serializable
data class FarmRecordDto(
    val id: String = "",
    val type: String = "",
    val batchId: String? = null,
    val batchCode: String? = null,
    val recordedOn: String = "",
    val quantity: Double? = null,
    val note: String? = null,
    val recordedBy: String? = null,
)

/** Body of POST /me/farms/{farmId}/records. Null fields are left out of the request. */
@Serializable
data class NewRecordDto(
    val type: String,
    val batchId: String? = null,
    val recordedOn: String,
    val quantity: Double? = null,
    val note: String? = null,
    /** Type-specific fields (cause, feed type, chicks weighed, ...). See RecordRules.detailsJson. */
    val details: JsonObject? = null,
)
