package rw.mworozi.mobile.data

import io.ktor.client.plugins.ResponseException
import kotlinx.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

data class CachedValue<T>(val value: T, val fromCache: Boolean, val warning: String? = null)

/** Network-first reference data with a visible cached fallback when the device is offline. */
suspend fun <T> cached(
    key: String,
    serializer: KSerializer<T>,
    store: KeyValueStore,
    json: Json,
    fetch: suspend () -> T,
): CachedValue<T> {
    val saved = store.getString(key)
    return try {
        val value = fetch()
        store.putString(key, json.encodeToString(serializer, value))
        CachedValue(value, fromCache = false)
    } catch (e: ResponseException) {
        if (e.response.status.value == 401) throw e
        if (saved == null) throw e
        CachedValue(
            json.decodeFromString(serializer, saved),
            fromCache = true,
            warning = "Offline: showing registration data saved on this device. ${e.message.orEmpty()}",
        )
    } catch (e: IOException) {
        if (saved == null) throw e
        CachedValue(
            json.decodeFromString(serializer, saved),
            fromCache = true,
            warning = "Offline: showing registration data saved on this device.",
        )
    }
}

suspend fun <T> cachedList(
    key: String,
    elementSerializer: KSerializer<T>,
    store: KeyValueStore,
    json: Json,
    fetch: suspend () -> List<T>,
): CachedValue<List<T>> = cached(key, ListSerializer(elementSerializer), store, json, fetch)
