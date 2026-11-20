package rw.mworozi.mobile.net

import android.content.Context
import okhttp3.Interceptor
import okhttp3.Response

/**
 * The session cookie the API sets on sign-in and registration. The API uses only this cookie (no bearer token),
 * so the app keeps it and sends it back on every request.
 *
 * TODO before release: move this into encrypted storage (Android Keystore).
 */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun cookieValue(): String? = prefs.getString(KEY, null)

    fun save(value: String?) {
        prefs.edit().apply {
            if (value.isNullOrEmpty()) remove(KEY) else putString(KEY, value)
        }.apply()
    }

    companion object {
        const val COOKIE_NAME = "mworozi_session"
        private const val KEY = "cookie"
    }
}

class SessionInterceptor(private val store: SessionStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val value = store.cookieValue()
        val request = if (value != null) {
            original.newBuilder().header("Cookie", "${SessionStore.COOKIE_NAME}=$value").build()
        } else {
            original
        }

        val response = chain.proceed(request)
        response.headers("Set-Cookie").forEach { header ->
            val pair = header.substringBefore(';')
            if (pair.startsWith("${SessionStore.COOKIE_NAME}=")) {
                // An empty value means the server signed the person out.
                store.save(pair.substringAfter('=').takeIf { it.isNotEmpty() })
            }
        }
        return response
    }
}
