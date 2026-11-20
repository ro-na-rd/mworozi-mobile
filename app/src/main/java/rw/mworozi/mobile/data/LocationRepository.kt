package rw.mworozi.mobile.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.MworoziApi
import kotlin.coroutines.resume

/** The village a site is in, found from its GPS point. */
data class VillageMatch(val village: AdminAreaDto, val exact: Boolean)

class LocationRepository(private val api: MworoziApi) {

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
