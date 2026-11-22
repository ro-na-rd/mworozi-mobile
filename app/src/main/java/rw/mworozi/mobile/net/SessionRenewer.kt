package rw.mworozi.mobile.net

import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import rw.mworozi.mobile.data.CredentialVault
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Signs in again with the saved details when the server session has ended (after 12 hours, or when the server
 * restarts). It runs in the background, so the person does not see a sign-in screen for queued work.
 */
class SessionRenewer(
    private val baseUrl: String,
    private val session: SessionStore,
    private val vault: CredentialVault,
    private val json: Json,
) {
    // Its own client, without the session interceptor or authenticator, so a failed renewal cannot loop.
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** True when the server session is back. False when there are no saved details, there is no connection, or a code is needed. */
    @Synchronized
    fun renew(): Boolean {
        val identifier = vault.identifier() ?: return false
        val password = vault.password() ?: return false
        val body = json.encodeToString(SignInDto.serializer(), SignInDto(identifier, password))
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(baseUrl + "auth/sign-in").post(body).build()
        return try {
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> {
                        val cookie = response.headers("Set-Cookie")
                            .map { it.substringBefore(';') }
                            .firstOrNull { it.startsWith("${SessionStore.COOKIE_NAME}=") }
                            ?.substringAfter('=')
                            ?.takeIf { it.isNotEmpty() }
                        if (cookie == null) {
                            false
                        } else {
                            session.save(cookie)
                            true
                        }
                    }
                    // The password was changed elsewhere: the saved one no longer works. The person signs in again.
                    401 -> {
                        vault.clear()
                        false
                    }
                    else -> false
                }
            }
        } catch (e: IOException) {
            false
        }
    }
}

/**
 * Called by OkHttp when the server answers 401: renews the session and sends the request again, once.
 * Sign-in requests themselves are never retried.
 */
class SessionAuthenticator(
    private val renewer: SessionRenewer,
    private val session: SessionStore,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/sign-in") || path.endsWith("/auth/sign-in/verify")) return null
        if (response.priorResponse != null) return null
        if (!renewer.renew()) return null
        val cookie = session.cookieValue() ?: return null
        return response.request.newBuilder()
            .header("Cookie", "${SessionStore.COOKIE_NAME}=$cookie")
            .build()
    }
}
