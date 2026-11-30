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
        /** Where the cookie is kept in the store (Android points it at its own session store). */
        const val COOKIE_KEY = "mworozi.session.cookie"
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

/** The session cookie set by a response: [value] null when the server removed it. */
internal data class SessionCookieChange(val value: String?)

/** A new cookie inside a header line: ", name=" (iOS joins several Set-Cookie headers into one line with commas). */
private val COOKIE_START = Regex(""",\s*(?=[A-Za-z0-9_.-]+=)""")

internal fun captureSessionCookie(response: HttpResponse, session: MworoziSessionCookie) {
    sessionCookieChange(response.headers.getAll(HttpHeaders.SetCookie).orEmpty())?.let { session.save(it.value) }
}

/**
 * What the Set-Cookie headers do to the session: a new value, a removal (value null), or nothing (null). The last
 * mworozi_session cookie wins, as in a browser. Commas inside an Expires date ("Tue, 01 Dec …") are not cookie breaks.
 */
internal fun sessionCookieChange(headers: List<String>): SessionCookieChange? {
    var change: SessionCookieChange? = null
    headers.flatMap { it.split(COOKIE_START) }.forEach { cookie ->
        val pair = cookie.trim().substringBefore(';')
        if (pair.startsWith("${MworoziSessionCookie.COOKIE_NAME}=")) {
            change = SessionCookieChange(pair.substringAfter('=').trim().takeIf(String::isNotEmpty))
        }
    }
    return change
}
