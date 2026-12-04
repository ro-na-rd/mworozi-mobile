package rw.mworozi.mobile.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import rw.mworozi.mobile.i18n.Text
import kotlin.coroutines.resume

private const val RWANDA_LAT = -1.9403
private const val RWANDA_LNG = 29.8739
private const val ESRI_URL = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"

private val EsriImagery = object : OnlineTileSourceBase(
    "EsriWorldImagery",
    0,
    19,
    256,
    "",
    arrayOf(ESRI_URL),
    "Imagery © Esri",
) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        ESRI_URL + MapTileIndex.getZoom(pMapTileIndex) + "/" +
            MapTileIndex.getY(pMapTileIndex) + "/" + MapTileIndex.getX(pMapTileIndex)
}

private class AndroidMapState {
    var view: MapView? = null
    var eventOverlay: MapEventsOverlay? = null
    var markers: List<Marker> = emptyList()
    var outlines: List<Polygon> = emptyList()
    var lastCenter: GeoCoordinate? = null
    var lastSatellite: Boolean? = null
    var lastMarkers: List<GeoMapMarker> = emptyList()
    var lastOutline: List<List<GeoCoordinate>> = emptyList()
}

@Composable
actual fun GeoMapView(
    modifier: Modifier,
    center: GeoCoordinate?,
    satellite: Boolean,
    markers: List<GeoMapMarker>,
    outline: List<List<GeoCoordinate>>,
    onCoordinateSelected: (GeoCoordinate) -> Unit,
    onMarkerSelected: (String) -> Unit,
) {
    val selectedCallback by rememberUpdatedState(onCoordinateSelected)
    val markerCallback by rememberUpdatedState(onMarkerSelected)
    val state = remember { AndroidMapState() }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            Configuration.getInstance().apply {
                userAgentValue = viewContext.packageName
                osmdroidBasePath = File(viewContext.filesDir, "osmdroid")
                osmdroidTileCache = File(viewContext.cacheDir, "osmdroid/tiles")
            }
            MapView(viewContext).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                controller.setZoom(7.0)
                controller.setCenter(GeoPoint(RWANDA_LAT, RWANDA_LNG))
                val events = MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                            selectedCallback(GeoCoordinate(point.latitude, point.longitude))
                            return true
                        }

                        override fun longPressHelper(point: GeoPoint): Boolean = false
                    },
                )
                overlays.add(events)
                state.view = this
                state.eventOverlay = events
            }
        },
        update = { mapView ->
            val source = if (satellite) EsriImagery else TileSourceFactory.MAPNIK
            if (state.lastSatellite != satellite) {
                state.lastSatellite = satellite
                mapView.setTileSource(source)
            }
            if (state.lastCenter != center) {
                state.lastCenter = center
                val target = center ?: GeoCoordinate(RWANDA_LAT, RWANDA_LNG)
                mapView.controller.setZoom(if (center == null) 7.0 else 16.0)
                mapView.controller.animateTo(GeoPoint(target.latitude, target.longitude))
            }
            if (state.lastMarkers != markers) {
                state.markers.forEach(mapView.overlays::remove)
                state.markers = markers.map { item ->
                    Marker(mapView).apply {
                        position = GeoPoint(item.latitude, item.longitude)
                        title = item.title
                        snippet = item.subtitle
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setOnMarkerClickListener { _, _ ->
                            markerCallback(item.id)
                            true
                        }
                    }
                }
                mapView.overlays.addAll(state.markers)
                state.lastMarkers = markers
            }
            if (state.lastOutline != outline) {
                state.outlines.forEach(mapView.overlays::remove)
                state.outlines = outline.filter { it.size >= 3 }.map { ring ->
                    Polygon(mapView).apply {
                        points = ring.map { GeoPoint(it.latitude, it.longitude) }
                        fillPaint.color = 0x2216A34A
                        outlinePaint.color = 0xFF16A34A.toInt()
                        outlinePaint.strokeWidth = 4f
                    }
                }
                mapView.overlays.addAll(0, state.outlines)
                state.lastOutline = outline
            }
            mapView.invalidate()
        },
    )
    DisposableEffect(state) {
        state.view?.onResume()
        onDispose {
            state.view?.onPause()
            state.view?.onDetach()
        }
    }
}

@Composable
actual fun UseCurrentLocationButton(
    modifier: Modifier,
    onLocation: (GeoCoordinate) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locationCallback by rememberUpdatedState(onLocation)
    val errorCallback by rememberUpdatedState(onError)
    var loading by remember { mutableStateOf(false) }

    fun readLocation() {
        loading = true
        scope.launch {
            try {
                val result = context.readCurrentLocation()
                if (result == null) errorCallback("Could not read your location. Turn on GPS and try again.")
                else locationCallback(result)
            } catch (e: SecurityException) {
                errorCallback("Could not read your location. Turn on GPS and try again.")
            } finally {
                loading = false
            }
        }
    }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) readLocation()
        else errorCallback("Allow location for Mworozi in Settings, then try again.")
    }

    Button(
        modifier = modifier,
        enabled = !loading,
        onClick = {
            val fineGranted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarseGranted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fineGranted || coarseGranted) readLocation()
            else permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
    ) {
        if (loading) CircularProgressIndicator() else Text("Use my current location")
    }
}

private suspend fun Context.readCurrentLocation(): GeoCoordinate? =
    suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationTokenSource()
        LocationServices.getFusedLocationProviderClient(this)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellation.token)
            .addOnSuccessListener { location ->
                if (continuation.isActive) {
                    continuation.resume(location?.let { GeoCoordinate(it.latitude, it.longitude) })
                }
            }
            .addOnFailureListener {
                if (continuation.isActive) continuation.resume(null)
            }
        continuation.invokeOnCancellation { cancellation.cancel() }
    }
