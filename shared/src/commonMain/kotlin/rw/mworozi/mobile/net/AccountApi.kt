package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

// My account (GET /me/account and its parts), as the web's My profile page: the profile, the password, the email,
// sign-in codes by email and where the person is signed in.

@Serializable
data class AccountProfileDto(
    val id: String = "",
    val farmerId: String? = null,
    val firstName: String = "",
    val lastName: String = "",
    val fullName: String = "",
    val email: String? = null,
    val phone: String? = null,
    /** en, fr or rw. */
    val language: String? = null,
)

@Serializable
data class AccountSecurityDto(
    val email: String? = null,
    val emailVerified: Boolean = false,
    /** A code is emailed at each sign-in. Off until the person turns it on. */
    val emailCodes: Boolean = false,
    /** The server can send emails; while false, sign-in cannot email a code. */
    val emailCodesAvailable: Boolean = false,
    val authenticatorApp: Boolean = false,
    /** EMAIL, AUTHENTICATOR or OFF: what sign-in asks for after the password. */
    val signInStep: String = "OFF",
    val recoveryCodesLeft: Int = 0,
)

@Serializable
data class AccountSessionDto(
    val id: String = "",
    val createdAt: String = "",
    val lastSeenAt: String = "",
    /** This phone. */
    val current: Boolean = false,
)

@Serializable
data class EmailChangeStartedDto(
    val sentTo: String = "",
    /** Without email on the server the address is saved at once. */
    val confirmed: Boolean = false,
)

@Serializable
internal data class UpdateNameDto(val firstName: String, val lastName: String)

@Serializable
internal data class EmailCodesDto(val on: Boolean, val currentPassword: String? = null)

@Serializable
internal data class NewEmailDto(val email: String, val currentPassword: String)

@Serializable
internal data class CodeDto(val code: String)

suspend fun MworoziHttpApi.account(): AccountProfileDto = http.get(url("me/account")).body()

suspend fun MworoziHttpApi.updateAccountName(firstName: String, lastName: String): AccountProfileDto =
    http.put(url("me/account")) {
        contentType(ContentType.Application.Json)
        setBody(UpdateNameDto(firstName.trim(), lastName.trim()))
    }.body()

/** Changes the password; the server checks the rules (12 characters or more, letters and a number, not the name). */
suspend fun MworoziHttpApi.changePassword(currentPassword: String, newPassword: String) {
    http.post(url("auth/change-password")) {
        contentType(ContentType.Application.Json)
        setBody(ChangePasswordDto(currentPassword, newPassword))
    }
}

suspend fun MworoziHttpApi.accountSecurity(): AccountSecurityDto = http.get(url("me/account/security")).body()

/** Turns sign-in codes by email on, or off (which needs the password). */
suspend fun MworoziHttpApi.setEmailCodes(on: Boolean, currentPassword: String?): AccountSecurityDto =
    http.put(url("me/account/security/email-codes")) {
        contentType(ContentType.Application.Json)
        setBody(EmailCodesDto(on, currentPassword))
    }.body()

/** Starts changing the email: a code goes to the new address, unless the server saved it at once. */
suspend fun MworoziHttpApi.startEmailChange(email: String, currentPassword: String): EmailChangeStartedDto =
    http.post(url("me/account/email")) {
        contentType(ContentType.Application.Json)
        setBody(NewEmailDto(email.trim(), currentPassword))
    }.body()

suspend fun MworoziHttpApi.confirmEmailChange(code: String): AccountProfileDto =
    http.post(url("me/account/email/confirm")) {
        contentType(ContentType.Application.Json)
        setBody(CodeDto(code.trim()))
    }.body()

suspend fun MworoziHttpApi.accountSessions(): List<AccountSessionDto> = http.get(url("me/account/sessions")).body()

suspend fun MworoziHttpApi.endAccountSession(id: String) {
    http.delete(url("me/account/sessions/${id.encodeURLPath()}"))
}

suspend fun MworoziHttpApi.signOutOtherSessions() {
    http.post(url("me/account/sessions/sign-out-others"))
}
