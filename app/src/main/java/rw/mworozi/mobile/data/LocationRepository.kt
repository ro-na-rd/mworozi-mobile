package rw.mworozi.mobile.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.MworoziApi
import java.io.IOException
import kotlin.coroutines.resume

/** The village a site is in, found from its GPS point. */
data class VillageMatch(val village: AdminAreaDto, val exact: Boolean)

class LocationRepository(private val api: MworoziApi, private val context: Context) {

    /** Rwanda's areas, bundled with the app (assets/seed/areas.json, from the API): the browser works offline. */
    private val bundled: Map<String, List<AdminAreaDto>> by lazy {
        try {
            val text = context.assets.open("seed/areas.json").bufferedReader().use { it.readText() }
            Json { ignoreUnknownKeys = true }.decodeFromString(
                MapSerializer(String.serializer(), ListSerializer(AdminAreaDto.serializer())),
                text,
            )
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** The five provinces: the top of the village browser. */
    suspend fun provinces(): List<AdminAreaDto> = try {
        api.provinces()
    } catch (e: IOException) {
        bundled["root"].orEmpty()
    }

    /** The areas one level down from [parent]. The browser stops at villages. */
    suspend fun children(parent: AdminAreaDto): List<AdminAreaDto> = try {
        api.children(parent.id)
    } catch (e: IOException) {
        bundled[parent.id.toString()].orEmpty()
    }

    /** Null when the API does not know a village for this point. */
    suspend fun villageAt(latitude: Double, longitude: Double): VillageMatch? {
        val result = api.locate(latitude.toString(), longitude.toString())
        val village = result.path.orEmpty().lastOrNull { it.level == "VILLAGE" } ?: return null
        return VillageMatch(village, result.exact)
    }
}

/**
 * The phone's current position, or null when it cannot be found (for example GPS is off).
 * The caller must already hold a location permission.
 */
@SuppressLint("MissingPermission")
suspend fun Context.currentLocation(): Location? = suspendCancellableCoroutine { continuation ->
    val cancellation = CancellationTokenSource()
    LocationServices.getFusedLocationProviderClient(this)
        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellation.token)
        .addOnSuccessListener { location -> continuation.resume(location) }
        .addOnFailureListener { continuation.resume(null) }
    continuation.invokeOnCancellation { cancellation.cancel() }
}
