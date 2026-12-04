@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package rw.mworozi.mobile.ui

import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DVar
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.Foundation.NSSelectorFromString
import platform.MapKit.MKAnnotationProtocol
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKCoordinateRegionMakeWithDistance
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKMarkerAnnotationView
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPolygon
import platform.MapKit.MKPolygonRenderer
import platform.MapKit.MKTileOverlay
import platform.MapKit.MKTileOverlayRenderer
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.addOverlay
import platform.MapKit.overlays
import platform.MapKit.removeOverlay
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIColor
import platform.darwin.NSObject
import rw.mworozi.mobile.i18n.Text

private const val RWANDA_LAT = -1.9403
private const val RWANDA_LNG = 29.8739
private const val OSM_TEMPLATE = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
private const val ESRI_TEMPLATE =
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"

private class MapTapHandler : NSObject() {
    var mapView: MKMapView? = null
    var onTap: ((GeoCoordinate) -> Unit)? = null
    private val recognizer = UITapGestureRecognizer(target = this, action = NSSelectorFromString("handleTap:")).apply {
        cancelsTouchesInView = false
    }

    fun attach(map: MKMapView) {
        mapView = map
        if (recognizer !in map.gestureRecognizers.orEmpty()) map.addGestureRecognizer(recognizer)
    }

    fun detach() {
        mapView?.removeGestureRecognizer(recognizer)
        mapView = null
    }

    @ObjCAction
    fun handleTap(sender: UITapGestureRecognizer) {
        val map = mapView ?: return
        val point = sender.locationInView(map)
        val coordinate = map.convertPoint(point, toCoordinateFromView = map)
        coordinate.useContents { onTap?.invoke(GeoCoordinate(latitude, longitude)) }
    }
}

private class NativeMapDelegate : NSObject(), MKMapViewDelegateProtocol {
    var onMarkerSelected: ((String) -> Unit)? = null

    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer =
        when (rendererForOverlay) {
            is MKTileOverlay -> MKTileOverlayRenderer(overlay = rendererForOverlay)
            is MKPolygon -> MKPolygonRenderer(overlay = rendererForOverlay).apply {
                fillColor = UIColor.colorWithRed(0.09, green = 0.64, blue = 0.29, alpha = 0.13)
                strokeColor = UIColor.colorWithRed(0.09, green = 0.64, blue = 0.29, alpha = 1.0)
                lineWidth = 2.0
            }
            else -> MKOverlayRenderer(overlay = rendererForOverlay)
        }

    @kotlinx.cinterop.ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, didSelectAnnotationView: MKAnnotationView) {
        val marker = didSelectAnnotationView.annotation as? MKPointAnnotation ?: return
        onMarkerSelected?.invoke(marker.subtitle.orEmpty())
    }

    @kotlinx.cinterop.ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, viewForAnnotation: MKAnnotationProtocol): MKAnnotationView? {
        if (viewForAnnotation !is MKPointAnnotation) return null
        val identifier = "mworozi-map-marker"
        val view = mapView.dequeueReusableAnnotationViewWithIdentifier(identifier)
            ?: MKMarkerAnnotationView(viewForAnnotation, identifier)
        view.annotation = viewForAnnotation
        view.canShowCallout = false
        return view
    }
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
    val coordinateCallback by rememberUpdatedState(onCoordinateSelected)
    val markerCallback by rememberUpdatedState(onMarkerSelected)
    val mapView = remember { MKMapView() }
    val tapHandler = remember { MapTapHandler() }
    val delegate = remember { NativeMapDelegate() }
    var lastCenter by remember { mutableStateOf<GeoCoordinate?>(null) }
    var lastSatellite by remember { mutableStateOf<Boolean?>(null) }
    var lastMarkers by remember { mutableStateOf<List<GeoMapMarker>>(emptyList()) }
    var lastOutline by remember { mutableStateOf<List<List<GeoCoordinate>>>(emptyList()) }
    var cameraInitialized by remember { mutableStateOf(false) }

    UIKitView(
        factory = { mapView },
        modifier = modifier,
        update = { map ->
            map.setDelegate(delegate)
            tapHandler.onTap = { coordinateCallback(it) }
            tapHandler.attach(map)
            delegate.onMarkerSelected = markerCallback

            if (lastSatellite != satellite) {
                map.overlays.filterIsInstance<MKTileOverlay>().forEach(map::removeOverlay)
                val template = if (satellite) ESRI_TEMPLATE else OSM_TEMPLATE
                val overlay = MKTileOverlay(uRLTemplate = template).apply {
                    setCanReplaceMapContent(true)
                }
                map.addOverlay(overlay)
                lastSatellite = satellite
            }
            if (!cameraInitialized || lastCenter != center) {
                lastCenter = center
                cameraInitialized = true
                val target = center ?: GeoCoordinate(RWANDA_LAT, RWANDA_LNG)
                map.setRegion(
                    MKCoordinateRegionMakeWithDistance(
                        CLLocationCoordinate2DMake(target.latitude, target.longitude),
                        if (center == null) 350_000.0 else 2_500.0,
                        if (center == null) 350_000.0 else 2_500.0,
                    ),
                    animated = center != null,
                )
            }
            if (lastMarkers != markers) {
                map.annotations.filterIsInstance<MKPointAnnotation>().forEach(map::removeAnnotation)
                markers.forEach { item ->
                    val annotation = MKPointAnnotation().apply {
                        setCoordinate(CLLocationCoordinate2DMake(item.latitude, item.longitude))
                        setTitle(item.title)
                        setSubtitle(item.id)
                    }
                    map.addAnnotation(annotation)
                }
                lastMarkers = markers
            }
            if (lastOutline != outline) {
                map.overlays.filterIsInstance<MKPolygon>().forEach(map::removeOverlay)
                outline.filter { it.size >= 3 }.forEach { ring ->
                    map.addOverlay(ring.toNativePolygon())
                }
                lastOutline = outline
            }
        },
    )
    DisposableEffect(mapView, tapHandler) {
        onDispose {
            tapHandler.detach()
            mapView.setDelegate(null)
        }
    }
}

private fun List<GeoCoordinate>.toNativePolygon(): MKPolygon = memScoped {
    val coordinates = allocArray<CLLocationCoordinate2DVar>(size)
    forEachIndexed { index, point ->
        coordinates[index].latitude = point.latitude
        coordinates[index].longitude = point.longitude
    }
    MKPolygon.polygonWithCoordinates(coordinates, size.toULong())
}

@Composable
actual fun UseCurrentLocationButton(
    modifier: Modifier,
    onLocation: (GeoCoordinate) -> Unit,
    onError: (String) -> Unit,
) {
    val locationCallback by rememberUpdatedState(onLocation)
    val errorCallback by rememberUpdatedState(onError)
    var loading by remember { mutableStateOf(false) }
    var requester by remember { mutableStateOf<OneShotLocationRequester?>(null) }

    Button(
        modifier = modifier,
        enabled = !loading,
        onClick = {
            loading = true
            requester = OneShotLocationRequester(
                onLocation = {
                    loading = false
                    locationCallback(it)
                },
                onError = {
                    loading = false
                    errorCallback(it)
                },
            ).also(OneShotLocationRequester::start)
        },
    ) {
        if (loading) CircularProgressIndicator() else Text("Use my current location")
    }
}

private class OneShotLocationRequester(
    private val onLocation: (GeoCoordinate) -> Unit,
    private val onError: (String) -> Unit,
) : NSObject(), CLLocationManagerDelegateProtocol {
    private val manager = CLLocationManager().apply {
        desiredAccuracy = kCLLocationAccuracyBest
        delegate = this@OneShotLocationRequester
    }
    private var finished = false

    fun start() {
        when (CLLocationManager.authorizationStatus()) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways -> manager.requestLocation()
            kCLAuthorizationStatusNotDetermined -> manager.requestWhenInUseAuthorization()
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted ->
                fail("Allow Mworozi to use location in Settings, then try again.")
            else -> fail("Location permission is unavailable.")
        }
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        when (manager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways -> manager.requestLocation()
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted ->
                fail("Allow Mworozi to use location in Settings, then try again.")
            else -> Unit
        }
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val location = didUpdateLocations.lastOrNull() as? CLLocation
        if (location == null) {
            fail("Could not read your location. Turn on Location Services and try again.")
            return
        }
        location.coordinate.useContents {
            finish(GeoCoordinate(latitude, longitude))
        }
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        fail("Could not read your location. Turn on Location Services and try again.")
    }

    private fun fail(message: String) {
        if (finished) return
        finished = true
        onError(message)
    }

    private fun finish(coordinate: GeoCoordinate) {
        if (finished) return
        finished = true
        onLocation(coordinate)
    }
}
