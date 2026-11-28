package rw.mworozi.mobile.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlinx.coroutines.launch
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
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.i18n.tf
import rw.mworozi.mobile.ui.theme.Muted

/** Rwanda's centre, where the map opens when no spot is chosen yet. */
private const val RWANDA_LAT = -1.9403
private const val RWANDA_LNG = 29.8739

/** Satellite imagery: Esri World Imagery (its terms and attribution apply). */
private const val IMAGERY_URL = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"

private val SATELLITE = object : OnlineTileSourceBase(
    "EsriWorldImagery",
    0,
    19,
    256,
    "",
    arrayOf(IMAGERY_URL),
    "Imagery © Esri",
) {
    // Esri orders the tile path as zoom/row/column, the reverse of the default.
    override fun getTileURLString(pMapTileIndex: Long): String =
        IMAGERY_URL + MapTileIndex.getZoom(pMapTileIndex) + "/" + MapTileIndex.getY(pMapTileIndex) + "/" + MapTileIndex.getX(pMapTileIndex)
}

/** Keeps the map view, its pin and its outline, so they can be changed without rebuilding the map. */
private class MapHolder {
    var view: MapView? = null
    var marker: Marker? = null
    var outlineKey: Any? = null
    var outlinePolygons: List<Polygon> = emptyList()
    var satellite: Boolean? = null
}

/** Inside Rwanda's bounding box (the border, roughly), as the design checks a pin. */
private fun inRwanda(lat: Double, lng: Double): Boolean = lat in -2.84..-1.05 && lng in 28.86..30.90

/**
 * Full-screen map for pinning a farm, as the design's map picker: tap the exact spot (tap again to move the pin),
 * see the coordinates, use the current location, then confirm.
 *
 * [outline] is the chosen village's outline, drawn in green. Without a pin, the map opens on that outline.
 * The satellite switch changes the imagery. The map fills the screen; the title bar and the buttons are white panels
 * laid over it. [onUseCurrentLocation] returns the phone's position, or null when it cannot be read.
 */
@Composable
fun MapPickerDialog(
    startLat: Double?,
    startLng: Double?,
    onUseCurrentLocation: suspend () -> Pair<Double, Double>?,
    onConfirm: (Double, Double) -> Unit,
    onDismiss: () -> Unit,
    title: String = t("Pin the farm on the map"),
    outline: List<List<Pair<Double, Double>>>? = null,
) {
    var picked by remember {
        mutableStateOf(if (startLat != null && startLng != null) GeoPoint(startLat, startLng) else null)
    }
    var message by remember { mutableStateOf<String?>(null) }
    var satellite by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val holder = remember { MapHolder() }
    var typedLat by remember { mutableStateOf("") }
    var typedLng by remember { mutableStateOf("") }

    // Moves the pin to typed coordinates. Returns the message to show when they cannot be used; null while typing.
    fun applyTyped(lat: String, lng: String): String? {
        val la = lat.trim().toDoubleOrNull() ?: return null
        val lo = lng.trim().toDoubleOrNull() ?: return null
        if (!inRwanda(la, lo)) return t("Those coordinates are outside Rwanda.")
        val point = GeoPoint(la, lo)
        picked = point
        holder.view?.controller?.animateTo(point)
        return null
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context: Context ->
                        // The tile cache goes in the app's own storage (the shared folder is not writable on
                        // Android 11 and later). The map service asks for an identifying user agent.
                        Configuration.getInstance().apply {
                            userAgentValue = context.packageName
                            osmdroidBasePath = File(context.filesDir, "osmdroid")
                            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
                        }
                        MapView(context).apply {
                            setTileSource(TileSourceFactory.MAPNIK)
                            setMultiTouchControls(true)
                            val start = picked
                            controller.setZoom(if (start != null) 17.0 else 8.0)
                            controller.setCenter(start ?: GeoPoint(RWANDA_LAT, RWANDA_LNG))
                            overlays.add(
                                MapEventsOverlay(
                                    object : MapEventsReceiver {
                                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                                            // As the design: a point outside Rwanda is not taken.
                                            if (!inRwanda(p.latitude, p.longitude)) {
                                                message = t("That point is outside Rwanda. Tap inside the border.")
                                                return true
                                            }
                                            picked = p
                                            message = null
                                            return true
                                        }

                                        override fun longPressHelper(p: GeoPoint): Boolean = false
                                    },
                                ),
                            )
                            onResume()
                            holder.view = this
                        }
                    },
                    update = { map ->
                        // Imagery: map or satellite, as the switch says.
                        if (holder.satellite != satellite) {
                            holder.satellite = satellite
                            map.setTileSource(if (satellite) SATELLITE else TileSourceFactory.MAPNIK)
                        }
                        // The village outline, drawn under the pin.
                        if (holder.outlineKey !== outline) {
                            holder.outlinePolygons.forEach { map.overlays.remove(it) }
                            holder.outlinePolygons = outline.orEmpty().filter { it.size >= 3 }.map { ring ->
                                Polygon(map).apply {
                                    points = ring.map { GeoPoint(it.first, it.second) }
                                    fillPaint.color = 0x2216A34A.toInt()
                                    outlinePaint.color = 0xFF16A34A.toInt()
                                    outlinePaint.strokeWidth = 4f
                                }
                            }
                            map.overlays.addAll(0, holder.outlinePolygons)
                            holder.outlineKey = outline
                            // With no pin yet, the map opens on the village: centred on its outline at a fixed zoom.
                            // (Fitting a bounding box before the map has a size froze the app on the emulator.)
                            if (picked == null) {
                                val all = outline.orEmpty().flatten()
                                if (all.isNotEmpty()) {
                                    map.controller.setZoom(15.0)
                                    map.controller.setCenter(GeoPoint(all.sumOf { it.first } / all.size, all.sumOf { it.second } / all.size))
                                }
                            }
                        }
                        holder.marker?.let { map.overlays.remove(it) }
                        holder.marker = null
                        picked?.let { p ->
                            val pin = Marker(map).apply {
                                position = p
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                this.title = t("Farm")
                            }
                            map.overlays.add(pin)
                            holder.marker = pin
                        }
                        map.invalidate()
                    },
                )

                // Title bar, laid over the top of the map.
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.White)
                        .statusBarsPadding(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(t("Tap the exact spot. Tap again to move the pin."), fontSize = 12.sp, color = Muted)
                        }
                        Row {
                            TextButton(onClick = { satellite = !satellite }) {
                                Text(if (satellite) t("Map") else t("Satellite"), maxLines = 1, softWrap = false)
                            }
                            TextButton(onClick = onDismiss) { Text(t("Cancel"), maxLines = 1, softWrap = false) }
                            // Also at the top: on some phones the dialog runs past the bottom of the screen, and the
                            // Confirm location button at the bottom of the panel cannot be reached.
                            TextButton(
                                onClick = { picked?.let { onConfirm(it.latitude, it.longitude) } },
                                enabled = picked != null,
                            ) { Text(t("Confirm"), maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                // Coordinates and buttons, laid over the bottom of the map.
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.White)
                        .navigationBarsPadding()
                        // The panel scrolls when the screen is short, so the Confirm button is always reachable.
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val p = picked
                    Text(
                        if (p == null) {
                            t("No spot chosen yet.")
                        } else {
                            tf("Pinned on the map: Latitude %1$.6f, Longitude %2$.6f", p.latitude, p.longitude)
                        },
                        fontSize = 12.sp,
                        color = Muted,
                    )
                    // Coordinates from a GPS device can be typed in; they are checked against Rwanda before the pin moves.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FormField(
                            label = t("Latitude"),
                            value = typedLat,
                            onChange = { v ->
                                typedLat = v
                                message = applyTyped(v, typedLng)
                            },
                            keyboard = KeyboardType.Decimal,
                            modifier = Modifier.weight(1f),
                        )
                        FormField(
                            label = t("Longitude"),
                            value = typedLng,
                            onChange = { v ->
                                typedLng = v
                                message = applyTyped(typedLat, v)
                            },
                            keyboard = KeyboardType.Decimal,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(t("Or type coordinates from a GPS device."), fontSize = 12.sp, color = Muted)
                    Text(
                        if (satellite) "Imagery © Esri" else "Map data © OpenStreetMap contributors",
                        fontSize = 10.sp,
                        color = Muted,
                    )
                    message?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                    SecondaryButton(
                        onClick = {
                            scope.launch {
                                val here = onUseCurrentLocation()
                                if (here == null) {
                                    message = t("Could not read your location. Allow location for Mworozi, turn on GPS, then try again.")
                                } else if (!inRwanda(here.first, here.second)) {
                                    message = t("Your device reports a location outside Rwanda. Tap the map instead.")
                                } else {
                                    val point = GeoPoint(here.first, here.second)
                                    picked = point
                                    holder.view?.controller?.animateTo(point)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(t("Use my current location"), fontSize = 14.sp) }
                    PrimaryButton(
                        onClick = { picked?.let { onConfirm(it.latitude, it.longitude) } },
                        enabled = picked != null,
                    ) { Text(t("Confirm location"), fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
}
