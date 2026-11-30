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

    /** Saving no cookie means signed out: the role of that session is forgotten too. */
    fun save(value: String?) {
        prefs.edit().apply {
            if (value.isNullOrEmpty()) {
                remove(KEY)
                remove(ROLE_KEY)
                remove(ROLE_NAME_KEY)
                remove(ROLE_SCOPE_KEY)
                remove(MUST_CHANGE_KEY)
                remove(FIRST_NAME_KEY)
            } else {
                putString(KEY, value)
            }
        }.apply()
    }

    /** The administrator role of the signed-in person (SYSTEM_ADMIN, NATIONAL_ADMIN, ASSOCIATION_ADMIN), or null for a farmer. */
    fun adminRole(): String? = prefs.getString(ROLE_KEY, null)

    /** Their name, and where their role applies (an association's name, or the government body). */
    fun adminName(): String? = prefs.getString(ROLE_NAME_KEY, null)

    fun adminScope(): String? = prefs.getString(ROLE_SCOPE_KEY, null)

    /** The signed-in person's given name, for the greeting on their farm's dashboard ("Hello, Alice"). */
    fun firstName(): String? = prefs.getString(FIRST_NAME_KEY, null)

    fun saveFirstName(name: String?) {
        prefs.edit().apply { putOrRemove(FIRST_NAME_KEY, name?.trim()) }.apply()
    }

    /** True when the person must choose their own password before using the app. */
    fun mustChangePassword(): Boolean = prefs.getBoolean(MUST_CHANGE_KEY, false)

    fun saveAdminRole(role: String?, name: String?, scope: String?, mustChange: Boolean) {
        prefs.edit().apply {
            putOrRemove(ROLE_KEY, role)
            putOrRemove(ROLE_NAME_KEY, name)
            putOrRemove(ROLE_SCOPE_KEY, scope)
            putBoolean(MUST_CHANGE_KEY, mustChange)
        }.apply()
    }

    private fun android.content.SharedPreferences.Editor.putOrRemove(key: String, value: String?) {
        if (value.isNullOrEmpty()) remove(key) else putString(key, value)
    }

    companion object {
        const val COOKIE_NAME = "mworozi_session"
        private const val KEY = "cookie"
        private const val ROLE_KEY = "adminRole"
        private const val ROLE_NAME_KEY = "adminName"
        private const val ROLE_SCOPE_KEY = "adminScope"
        private const val MUST_CHANGE_KEY = "mustChangePassword"
        private const val FIRST_NAME_KEY = "firstName"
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
        // Sending a queued registration creates the new person's account, and the server signs that person in. The
        // phone keeps whoever is using it (an administrator, a field agent, or nobody): the farmer signs in themselves.
        if (original.method == "POST" && original.url.encodedPath.endsWith("/registrations")) return response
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
