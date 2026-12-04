package rw.mworozi.mobile.ui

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import rw.mworozi.mobile.i18n.Text

data class GeoCoordinate(val latitude: Double, val longitude: Double)

data class GeoMapMarker(
    val id: String,
    val title: String,
    val latitude: Double,
    val longitude: Double,
    val subtitle: String? = null,
)

@Composable
expect fun GeoMapView(
    modifier: Modifier,
    center: GeoCoordinate?,
    satellite: Boolean,
    markers: List<GeoMapMarker>,
    outline: List<List<GeoCoordinate>>,
    onCoordinateSelected: (GeoCoordinate) -> Unit,
    onMarkerSelected: (String) -> Unit,
)

@Composable
expect fun UseCurrentLocationButton(
    modifier: Modifier,
    onLocation: (GeoCoordinate) -> Unit,
    onError: (String) -> Unit,
)

fun isWithinRwanda(latitude: Double, longitude: Double): Boolean =
    latitude in -2.84..-1.05 && longitude in 28.86..30.90

fun geoJsonOutline(feature: JsonObject): List<List<GeoCoordinate>> {
    val geometry = feature["geometry"] as? JsonObject ?: return emptyList()
    val coordinates = geometry["coordinates"] as? JsonArray ?: return emptyList()

    fun ring(element: JsonElement): List<GeoCoordinate> =
        (element as? JsonArray).orEmpty().mapNotNull { point ->
            val pair = (point as? JsonArray).orEmpty()
            val longitude = (pair.getOrNull(0) as? JsonPrimitive)?.doubleOrNull
            val latitude = (pair.getOrNull(1) as? JsonPrimitive)?.doubleOrNull
            if (latitude != null && longitude != null) GeoCoordinate(latitude, longitude) else null
        }

    return when ((geometry["type"] as? JsonPrimitive)?.contentOrNull) {
        "Polygon" -> coordinates.mapNotNull { ring(it).takeIf { points -> points.size >= 3 } }
        "MultiPolygon" -> coordinates.flatMap { polygon ->
            (polygon as? JsonArray).orEmpty().mapNotNull { ring(it).takeIf { points -> points.size >= 3 } }
        }
        else -> emptyList()
    }
}

@Composable
fun MapPinPickerDialog(
    startLatitude: Double?,
    startLongitude: Double?,
    outline: List<List<GeoCoordinate>> = emptyList(),
    infoMessage: String? = null,
    onConfirm: (Double, Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(startLatitude, startLongitude) {
        mutableStateOf(
            if (startLatitude != null && startLongitude != null && isWithinRwanda(startLatitude, startLongitude)) {
                GeoCoordinate(startLatitude, startLongitude)
            } else {
                null
            },
        )
    }
    var latitude by remember(startLatitude) { mutableStateOf(startLatitude?.toString().orEmpty()) }
    var longitude by remember(startLongitude) { mutableStateOf(startLongitude?.toString().orEmpty()) }
    var error by remember(startLatitude, startLongitude) {
        mutableStateOf(
            if (startLatitude != null && startLongitude != null && !isWithinRwanda(startLatitude, startLongitude)) {
                "Those coordinates are outside Rwanda."
            } else {
                null
            },
        )
    }
    var satellite by remember { mutableStateOf(false) }

    fun applyCoordinates(lat: String, lng: String) {
        val parsedLat = lat.trim().toDoubleOrNull()
        val parsedLng = lng.trim().toDoubleOrNull()
        if (parsedLat == null || parsedLng == null) {
            selected = null
            error = null
            return
        }
        if (!isWithinRwanda(parsedLat, parsedLng)) {
            selected = null
            error = "Those coordinates are outside Rwanda."
            return
        }
        selected = GeoCoordinate(parsedLat, parsedLng)
        error = null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Box(Modifier.fillMaxSize()) {
                GeoMapView(
                    modifier = Modifier.fillMaxSize(),
                    center = selected,
                    satellite = satellite,
                    markers = selected?.let {
                        listOf(GeoMapMarker("registration-pin", "Farm", it.latitude, it.longitude))
                    }.orEmpty(),
                    outline = outline,
                    onCoordinateSelected = { point ->
                        if (isWithinRwanda(point.latitude, point.longitude)) {
                            selected = point
                            latitude = point.latitude.toString()
                            longitude = point.longitude.toString()
                            error = null
                        } else {
                            error = "That point is outside Rwanda. Choose a point inside the country."
                        }
                    },
                    onMarkerSelected = {},
                )
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.White)
                        .statusBarsPadding(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 4.dp)) {
                            Text("Pin the farm on the map", fontWeight = FontWeight.SemiBold)
                            Text("Tap the exact spot. Tap again to move the pin.", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { satellite = !satellite }) {
                            Text(if (satellite) "Map" else "Satellite")
                        }
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        TextButton(
                            onClick = { selected?.let { onConfirm(it.latitude, it.longitude) } },
                            enabled = selected != null,
                        ) { Text("Confirm", fontWeight = FontWeight.SemiBold) }
                    }
                    HorizontalDivider()
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.White)
                        .navigationBarsPadding()
                        .heightIn(max = 350.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        selected?.let {
                            "Pinned on the map: Latitude ${it.latitude}, Longitude ${it.longitude}"
                        } ?: "No spot chosen yet.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = latitude,
                            onValueChange = {
                                latitude = it
                                applyCoordinates(it, longitude)
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text("Latitude") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = longitude,
                            onValueChange = {
                                longitude = it
                                applyCoordinates(latitude, it)
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text("Longitude") },
                            singleLine = true,
                        )
                    }
                    Text("Or type coordinates from a GPS device.", style = MaterialTheme.typography.bodySmall)
                    Text(
                        if (satellite) "Imagery © Esri" else "Map data © OpenStreetMap contributors",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    infoMessage?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    UseCurrentLocationButton(
                        modifier = Modifier.fillMaxWidth(),
                        onLocation = { point ->
                            if (isWithinRwanda(point.latitude, point.longitude)) {
                                selected = point
                                latitude = point.latitude.toString()
                                longitude = point.longitude.toString()
                                error = null
                            } else {
                                error = "Your device reports a location outside Rwanda."
                            }
                        },
                        onError = { error = it },
                    )
                }
            }
        }
    }
}
