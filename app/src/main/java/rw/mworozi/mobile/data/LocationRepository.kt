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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.double
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.MworoziApi
import java.io.IOException
import kotlin.coroutines.resume

/** The village a site is in, found from its GPS point. */
data class VillageMatch(val village: AdminAreaDto, val exact: Boolean, val path: List<AdminAreaDto> = emptyList())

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

    /** The village outline as rings of (lat, lng) points. Null when the village has no outline or the API is unreachable. */
    suspend fun outline(villageId: Int): List<List<Pair<Double, Double>>>? {
        return try {
            val geometry = api.boundary(villageId)["geometry"] as? JsonObject ?: return null
            val coords = geometry["coordinates"] as? JsonArray ?: return null
            fun ring(element: JsonElement): List<Pair<Double, Double>> = (element as JsonArray).map { point ->
                val xy = point as JsonArray
                xy[1].jsonPrimitive.double to xy[0].jsonPrimitive.double
            }
            if ((geometry["type"] as? JsonPrimitive)?.content == "Polygon") {
                coords.map { ring(it) }
            } else {
                coords.flatMap { polygon -> (polygon as JsonArray).map { ring(it) } }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Null when the API does not know a village for this point. */
    suspend fun villageAt(latitude: Double, longitude: Double): VillageMatch? {
        val result = api.locate(latitude.toString(), longitude.toString())
        val village = result.path.orEmpty().lastOrNull { it.level == "VILLAGE" } ?: return null
        return VillageMatch(village, result.exact, result.path.orEmpty())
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

/** Distance in kilometres between two points (haversine). */
fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * 6371.0 * asin(sqrt(a))
}
