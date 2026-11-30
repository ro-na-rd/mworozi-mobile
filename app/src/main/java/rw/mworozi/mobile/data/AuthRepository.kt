package rw.mworozi.mobile.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import rw.mworozi.mobile.net.ChangePasswordDto
import rw.mworozi.mobile.net.ForgotPasswordDto
import rw.mworozi.mobile.net.ResetPasswordDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.SessionStore
import rw.mworozi.mobile.net.SignInDto
import rw.mworozi.mobile.net.TwoStepDto
import rw.mworozi.mobile.net.VerifySignInDto
import java.io.IOException

/** Signing in with email and password, and the second step when the person has turned it on. */
class AuthRepository(
    private val api: MworoziApi,
    private val json: Json,
    private val session: SessionStore,
    private val vault: CredentialVault,
) {

    /** The details of a sign-in waiting for its second step; saved once the code is accepted. */
    private var pendingCredentials: Pair<String, String>? = null

    sealed interface SignInResult {
        /** The session cookie is now stored; farm screens can load. */
        data object SignedIn : SignInResult

        /** A code was sent (email) or comes from the authenticator app. Finish with [verify]. */
        data class NeedsCode(val token: String, val method: String) : SignInResult

        data class Failed(val message: String) : SignInResult
    }

    /**
     * True when this phone has an account: a session cookie, or the saved details it can sign in with offline.
     * The server session is renewed from the saved details whenever it has ended.
     */
    val isSignedIn: Boolean get() = session.cookieValue() != null || vault.hasCredentials()

    /** The administrator role saved for this phone's session, or null for a farmer (or nobody signed in). */
    val adminRole: String? get() = session.adminRole()

    /** True when the signed-in person administers something: the admin and association screens apply. */
    val isAdmin: Boolean get() = adminRole != null

    val adminName: String? get() = session.adminName()

    val adminScope: String? get() = session.adminScope()

    /** The signed-in person's given name, for their dashboard's greeting. */
    val firstName: String get() = session.firstName().orEmpty()

    /** True until the person has chosen their own password (an issued one was used to sign in). */
    val mustChangePassword: Boolean get() = session.mustChangePassword()

    sealed interface ChangePasswordResult {
        data object Changed : ChangePasswordResult
        data class Failed(val message: String) : ChangePasswordResult
    }

    /** Chooses a new password. The server signs out the person's other browsers and emails a notice. */
    suspend fun changePassword(current: String, new: String): ChangePasswordResult = try {
        val response = api.changePassword(ChangePasswordDto(currentPassword = current, newPassword = new))
        val code = response.code()
        val errorText = response.errorBody()?.string().orEmpty()
        response.body()?.close()
        when {
            response.isSuccessful -> {
                // The saved password is the new one, so offline sign-in and session renewal keep working.
                vault.identifier()?.let { vault.save(it, new) }
                refreshRole()
                ChangePasswordResult.Changed
            }
            code == 401 -> ChangePasswordResult.Failed("Your sign-in has ended. Sign in again.")
            // The server says which rule failed, e.g. "Do not use your name in the password." Show that.
            code == 400 -> ChangePasswordResult.Failed(
                serverMessage(errorText)
                    ?: "The current password is not correct, or the new one is not strong enough: at least 12 characters, letters and a number, and not your name.",
            )
            else -> ChangePasswordResult.Failed("The server is not available. Try again later.")
        }
    } catch (e: IOException) {
        ChangePasswordResult.Failed("No connection. Change the password when the phone is online.")
    }

    /**
     * Asks the server who is signed in and keeps their administrator role on the phone.
     * UPDATED: the role is current. OFFLINE: no answer; the saved role is kept. SIGNED_OUT: the server no longer knows the session.
     */
    /**
     * Uses another of the person's roles (an association they administer). Needs a connection: the server
     * switches the session, then the saved role is refreshed. Throws when the switch is refused or offline.
     */
    suspend fun switchRole(roleId: String): RoleRefresh {
        api.switchRole(rw.mworozi.mobile.net.SwitchRoleDto(roleId))
        return refreshRole()
    }

    suspend fun refreshRole(): RoleRefresh = try {
        val me = api.me()
        val scope = me.association?.name?.takeIf { it.isNotBlank() }
            ?: me.organisation?.name?.takeIf { it.isNotBlank() }
            ?: if (me.adminRole == "SYSTEM_ADMIN") "All associations" else null
        session.saveAdminRole(
            role = me.adminRole,
            name = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { null },
            scope = scope,
            mustChange = me.mustChangePassword,
        )
        session.saveFirstName(me.firstName)
        RoleRefresh.UPDATED
    } catch (e: HttpException) {
        if (e.code() == 401) {
            session.save(null)
            RoleRefresh.SIGNED_OUT
        } else {
            RoleRefresh.OFFLINE
        }
    } catch (e: IOException) {
        RoleRefresh.OFFLINE
    }

    enum class RoleRefresh { UPDATED, OFFLINE, SIGNED_OUT }

    sealed interface ResetResult {
        data object Done : ResetResult
        data class Failed(val message: String) : ResetResult
    }

    /** Emails a 6-digit reset code. The answer is the same whether or not the account exists. */
    suspend fun requestPasswordReset(identifier: String): ResetResult = try {
        val response = api.forgotPassword(ForgotPasswordDto(identifier.trim()))
        val code = response.code()
        response.body()?.close()
        when {
            response.isSuccessful -> ResetResult.Done
            code == 503 -> ResetResult.Failed("Codes cannot be sent right now. Ask your association for help.")
            else -> ResetResult.Failed("The server is not available. Try again later.")
        }
    } catch (e: IOException) {
        ResetResult.Failed("No connection. Ask for the code when the phone is online.")
    }

    /** Sets the new password with the emailed code. The saved password is updated too, so this phone can still sign in offline. */
    suspend fun resetPassword(identifier: String, code: String, newPassword: String): ResetResult = try {
        val response = api.resetPassword(ResetPasswordDto(identifier.trim(), code.trim(), newPassword))
        val status = response.code()
        val errorText = response.errorBody()?.string().orEmpty()
        response.body()?.close()
        when {
            response.isSuccessful -> {
                vault.identifier()?.takeIf { it.equals(identifier.trim(), ignoreCase = true) }?.let { vault.save(it, newPassword) }
                ResetResult.Done
            }
            status == 400 -> ResetResult.Failed(
                serverMessage(errorText) ?: "That code is not correct, or it has expired. Ask for a new one.",
            )
            else -> ResetResult.Failed("The server is not available. Try again later.")
        }
    } catch (e: IOException) {
        ResetResult.Failed("No connection. Reset the password when the phone is online.")
    }

    /**
     * Signs in with the server when there is a connection. Without one, the details are checked against the saved
     * ones, so the app opens offline. The first sign-in on a phone needs a connection: the server has to check it.
     */
    suspend fun signIn(identifier: String, password: String): SignInResult = try {
        val response = api.signIn(SignInDto(identifier.trim(), password))
        when {
            // 202: a second step is needed. The answer carries a token to finish with.
            response.code() == 202 -> {
                val two = json.decodeFromString(TwoStepDto.serializer(), response.body()?.string().orEmpty())
                if (two.token.isBlank()) {
                    SignInResult.Failed("The server asked for a second step but did not say how. Try again.")
                } else {
                    pendingCredentials = identifier.trim() to password
                    SignInResult.NeedsCode(two.token, two.method)
                }
            }
            response.isSuccessful -> {
                vault.save(identifier.trim(), password)
                refreshRole()
                SignInResult.SignedIn
            }
            response.code() == 401 -> SignInResult.Failed("The email or password is not correct.")
            response.code() == 400 -> SignInResult.Failed("Check the email and password, then try again.")
            else -> SignInResult.Failed("The server is not available. Try again later.")
        }
    } catch (e: javax.net.ssl.SSLException) {
        // Reached a server, but not mworozi.rw's own certificate: a network or antivirus that inspects secure traffic.
        if (vault.matches(identifier, password)) {
            SignInResult.SignedIn
        } else {
            SignInResult.Failed(
                "A secure connection to mworozi.rw could not be made on this network. Check the phone's date and time, " +
                    "or try another network (for example mobile data).",
            )
        }
    } catch (e: IOException) {
        offlineSignIn(identifier, password)
    } catch (e: SerializationException) {
        SignInResult.Failed("The server sent an answer the app does not understand.")
    }

    /** No connection: the typed details must be the ones saved on this phone. */
    private fun offlineSignIn(identifier: String, password: String): SignInResult =
        if (vault.matches(identifier, password)) {
            SignInResult.SignedIn
        } else {
            SignInResult.Failed("Sign in once while online. After that, this phone signs you in without a connection.")
        }

    suspend fun verify(token: String, code: String): SignInResult = try {
        api.verifySignIn(VerifySignInDto(token = token, code = code.trim()))
        pendingCredentials?.let { (identifier, password) -> vault.save(identifier, password) }
        pendingCredentials = null
        refreshRole()
        SignInResult.SignedIn
    } catch (e: HttpException) {
        if (e.code() == 400 || e.code() == 401) {
            SignInResult.Failed("That code is not correct, or it has expired. Sign in again.")
        } else {
            SignInResult.Failed("The server is not available. Try again later.")
        }
    } catch (e: IOException) {
        SignInResult.Failed("No connection. Enter the code when the phone is online.")
    }

    /**
     * The message from an API error, e.g. "newPassword: Do not use your name in the password." becomes
     * "Do not use your name in the password.". Null when the answer has no readable message.
     */
    private fun serverMessage(body: String): String? = try {
        when (val message = json.parseToJsonElement(body).jsonObject["message"]) {
            is JsonArray -> message.joinToString(" ") { it.jsonPrimitive.content }
            is JsonPrimitive -> message.content
            else -> null
        }?.let { if (": " in it) it.substringAfter(": ") else it }?.ifBlank { null }
    } catch (e: Exception) {
        null
    }

    /**
     * Forgets the account on this phone: the session, the role and the saved details. The server keeps its own
     * record of the session until it expires.
     */
    fun signOut() {
        session.save(null)
        vault.clear()
        pendingCredentials = null
    }
}
