package rw.mworozi.mobile.net

import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import rw.mworozi.mobile.data.KeyValueStore

class MworoziSessionCookie(private val store: KeyValueStore) {

    fun read(): String? = store.getString(COOKIE_KEY)

    fun save(value: String?) {
        if (value.isNullOrEmpty()) {
            store.remove(COOKIE_KEY)
        } else {
            store.putString(COOKIE_KEY, value)
        }
    }

    companion object {
        const val COOKIE_NAME = "mworozi_session"
        private const val COOKIE_KEY = "mworozi.session.cookie"
    }
}

internal fun sessionCookiePlugin(session: MworoziSessionCookie) =
    createClientPlugin("MworoziSessionCookie") {
        onRequest { request, _ ->
            session.read()?.let { value ->
                request.headers.append(
                    HttpHeaders.Cookie,
                    "${MworoziSessionCookie.COOKIE_NAME}=$value",
                )
            }
        }
        onResponse { response ->
            captureSessionCookie(response, session)
        }
    }

private fun captureSessionCookie(response: HttpResponse, session: MworoziSessionCookie) {
    response.headers.getAll(HttpHeaders.SetCookie).orEmpty().forEach { header ->
        val pair = header.substringBefore(';')
        if (pair.startsWith("${MworoziSessionCookie.COOKIE_NAME}=")) {
            session.save(pair.substringAfter('=').takeIf(String::isNotEmpty))
        }
    }
}
