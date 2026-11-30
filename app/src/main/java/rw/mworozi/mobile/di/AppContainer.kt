package rw.mworozi.mobile.di

import android.content.Context
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import rw.mworozi.mobile.BuildConfig
import rw.mworozi.mobile.data.AdminRepository
import rw.mworozi.mobile.data.AuthRepository
import rw.mworozi.mobile.data.CredentialVault
import rw.mworozi.mobile.net.SessionAuthenticator
import rw.mworozi.mobile.net.SessionRenewer
import rw.mworozi.mobile.data.DraftRepository
import rw.mworozi.mobile.data.FarmRepository
import rw.mworozi.mobile.data.LocationRepository
import rw.mworozi.mobile.data.OnboardingStore
import rw.mworozi.mobile.data.ReferenceRepository
import rw.mworozi.mobile.data.RegistrationRepository
import rw.mworozi.mobile.db.AppDatabase
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.SessionInterceptor
import rw.mworozi.mobile.net.SessionStore
import java.util.concurrent.TimeUnit

/** Builds the app's dependencies once. Kept deliberately small: no DI framework yet. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    private val session = SessionStore(appContext)

    /**
     * The API is strict about request fields (it rejects unknown ones), so requests never contain extra keys.
     * Null values are left out of requests, and defaults are written, so the body matches what the API documents.
     */
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        // The server writes null for empty values (e.g. records made on the web): read as the field's default.
        coerceInputValues = true
    }

    private val vault = CredentialVault(appContext)

    private val renewer = SessionRenewer(BuildConfig.API_BASE_URL, session, vault, json)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(SessionInterceptor(session))
        // A 401 (the server session ended) renews the session with the saved details and retries once.
        .authenticator(SessionAuthenticator(renewer, session))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val api: MworoziApi = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(httpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(MworoziApi::class.java)

    private val database = AppDatabase.build(appContext)

    val reference = ReferenceRepository(api, json, appContext)
    val locations = LocationRepository(api, appContext)
    val registrations = RegistrationRepository(database.pendingRegistrations(), api, locations, json, appContext)
    val auth = AuthRepository(api, json, session, vault)
    val onboarding = OnboardingStore(appContext)
    val farms = FarmRepository(api, database.pendingRecords(), database.cache(), json, appContext, database.pendingBatches())
    val drafts = DraftRepository(api, json)
    val admin = AdminRepository(api, database.pendingDecisions(), database.cache(), json, appContext)

    /**
     * Storage for the shared screens (the farmer dashboards…): the phone's own storage, except the session cookie,
     * which is the same one the rest of the app uses, so both stay signed in together.
     */
    val sharedStore: rw.mworozi.mobile.data.KeyValueStore = object : rw.mworozi.mobile.data.KeyValueStore {
        private val plain = rw.mworozi.mobile.data.AndroidKeyValueStore(appContext)
        private val cookieKey = rw.mworozi.mobile.net.MworoziSessionCookie.COOKIE_KEY
        override fun getString(key: String): String? = if (key == cookieKey) session.cookieValue() else plain.getString(key)
        override fun putString(key: String, value: String) = if (key == cookieKey) session.save(value) else plain.putString(key, value)
        override fun remove(key: String) = if (key == cookieKey) session.save(null) else plain.remove(key)
    }

    /** The shared Kotlin client, for the shared screens. */
    val sharedApi: rw.mworozi.mobile.net.MworoziHttpApi by lazy {
        rw.mworozi.mobile.net.MworoziHttpApi(
            baseUrl = BuildConfig.API_BASE_URL,
            session = rw.mworozi.mobile.net.MworoziSessionCookie(sharedStore),
        )
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Signing out on purpose: the next person on this phone does not see this person's saved pages (farms, members,
     * dashboards). Work waiting to be sent stays in its queues.
     */
    fun signOutAndForget() {
        auth.signOut()
        background.launch { database.cache().clear() }
    }
}
