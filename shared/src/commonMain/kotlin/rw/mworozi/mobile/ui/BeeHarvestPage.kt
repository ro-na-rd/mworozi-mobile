package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.BeeApiaryOptionDto
import rw.mworozi.mobile.net.BeeHarvestDto
import rw.mworozi.mobile.net.BeeOptionDto
import rw.mworozi.mobile.net.CorrectHarvestDto
import rw.mworozi.mobile.net.LogHarvestDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.UseHarvestDto
import rw.mworozi.mobile.net.apiaries
import rw.mworozi.mobile.net.beeLists
import rw.mworozi.mobile.net.correctHarvest
import rw.mworozi.mobile.net.harvests
import rw.mworozi.mobile.net.logHarvest
import rw.mworozi.mobile.net.useHarvest
import rw.mworozi.mobile.platform.currentTimestampMillis

// Lets a beekeeper log a harvest of any bee product, and record its later use or a correction, against the live
// mworozi.rw apiculture routes. Mirrors the web's harvest, harvestUse and harvestFix forms (bee-dialogs.tsx /
// bee-api.ts). Shared by Android and iOS; the read-only beeBoard() in FarmerDashboards.kt only shows the dashboard.

private val BeeProductFallback = listOf(
    BeeOptionDto("HONEY", "Honey"),
    BeeOptionDto("BEESWAX", "Beeswax"),
    BeeOptionDto("PROPOLIS", "Propolis"),
    BeeOptionDto("POLLEN", "Pollen"),
    BeeOptionDto("ROYAL_JELLY", "Royal jelly"),
    BeeOptionDto("OTHER", "Other"),
)

private val BeeDestinationFallback = listOf(
    BeeOptionDto("STORED", "Stored"),
    BeeOptionDto("COOP", "Delivered to the cooperative"),
    BeeOptionDto("HOUSEHOLD", "Kept for household use"),
    BeeOptionDto("OTHER", "Other"),
)

/**
 * The beekeeper's harvest page: past harvests, and a form to log a new one. [onBack] returns to the dashboard;
 * [onSessionEnded] fires when the server says the session has ended (401).
 */
@Composable
fun BeeHarvestPage(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    onSessionEnded: () -> Unit,
    onBack: () -> Unit,
) {
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var apiaries by remember { mutableStateOf<List<BeeApiaryOptionDto>>(emptyList()) }
    var harvestList by remember { mutableStateOf<List<BeeHarvestDto>>(emptyList()) }
    var lists by remember { mutableStateOf<Map<String, List<BeeOptionDto>>>(emptyMap()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(refresh) {
        loading = true
        message = null
        suspend fun <T> load(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): T? = try {
            val r = cached("bee.harvest.$key", serializer, store, json, fetch)
            if (r.fromCache) fromCache = true
            r.warning?.let { message = it }
            r.value
        } catch (e: ResponseException) {
            when (e.response.status.value) {
                401 -> onSessionEnded()
                403 -> message = t("Your account cannot log harvests.")
                404 -> message = t("Not found.")
                else -> message = t("The server is not available. Try again later.")
            }
            null
        } catch (e: IOException) {
            message = t("No connection, and nothing is saved on this phone yet. Connect once to load it.")
            null
        } catch (e: SerializationException) {
            message = t("The server sent an answer the app does not understand.")
            null
        }
        load("apiaries", ListSerializer(BeeApiaryOptionDto.serializer())) { api.apiaries() }?.let { apiaries = it }
        load("harvests", ListSerializer(BeeHarvestDto.serializer())) { api.harvests() }?.let { harvestList = it }
        load("lists", MapSerializer(String.serializer(), ListSerializer(BeeOptionDto.serializer()))) { api.beeLists() }?.let { lists = it }
        loading = false
    }

    val products = lists["bee-harvest-products"]?.takeIf { it.isNotEmpty() } ?: BeeProductFallback
    val destinations = (lists["bee-harvest-destinations"]?.takeIf { it.isNotEmpty() } ?: BeeDestinationFallback)
        .filter { it.value != "MARKET" }
    // Records are kept on approved apiaries only, as on the web.
    val loggableApiaries = apiaries.filter { it.status == "ACTIVE" || it.status == "LOW_OCCUPANCY" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("← " + t("Dashboard"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Harvests"), fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
                DashMuted(t("Record a harvest of honey, beeswax, propolis or another bee product."))
            }
        }
        message?.let { item { DashNote(it) } }
        if (loading && apiaries.isEmpty() && harvestList.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        }
        item {
            if (loggableApiaries.isEmpty() && !loading) {
                DashPanel(t("Log a harvest")) {
                    DashMuted(t("No approved apiary yet. An apiary must be approved before a harvest can be logged against it."))
                }
            } else if (loggableApiaries.isNotEmpty()) {
                HarvestForm(
                    apiaries = loggableApiaries,
                    products = products,
                    destinations = destinations,
                    onSaved = { refresh++ },
                    save = { apiaryId, body -> api.logHarvest(apiaryId, body) },
                    onSessionEnded = onSessionEnded,
                )
            }
        }
        item {
            DashPanel(t("Recent harvests")) {
                if (loading && harvestList.isEmpty()) {
                    DashMuted(t("Loading…"))
                } else if (harvestList.isEmpty()) {
                    DashMuted(t("No harvest recorded yet."))
                } else {
                    harvestList.sortedByDescending { it.harvestedOn }.forEach { h ->
                        HarvestRow(
                            harvest = h,
                            destinations = destinations,
                            onUse = { body -> api.useHarvest(h.id, body) },
                            onCorrect = { body -> api.correctHarvest(h.id, body) },
                            onSaved = { refresh++ },
                            onSessionEnded = onSessionEnded,
                        )
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

@Composable
private fun HarvestForm(
    apiaries: List<BeeApiaryOptionDto>,
    products: List<BeeOptionDto>,
    destinations: List<BeeOptionDto>,
    save: suspend (apiaryId: String, body: LogHarvestDto) -> BeeHarvestDto,
    onSaved: () -> Unit,
    onSessionEnded: () -> Unit,
) {
    var apiaryId by remember { mutableStateOf<String?>(null) }
    var product by remember { mutableStateOf<String?>(null) }
    var destination by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf(beeToday()) }
    var qty by remember { mutableStateOf("") }
    var hives by remember { mutableStateOf("") }
    var other by remember { mutableStateOf("") }
    var moisture by remember { mutableStateOf("") }
    var brix by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("") }
    var lot by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val effectiveApiary = apiaryId?.takeIf { id -> apiaries.any { it.id == id } } ?: apiaries.firstOrNull()?.id.orEmpty()
    val effectiveProduct = product?.takeIf { p -> products.any { it.value == p } } ?: products.firstOrNull()?.value.orEmpty()
    val effectiveDestination = destination?.takeIf { d -> destinations.any { it.value == d } } ?: destinations.firstOrNull()?.value.orEmpty()
    val grams = effectiveProduct == "ROYAL_JELLY"
    val honey = effectiveProduct == "HONEY"

    DashPanel(t("Log a harvest"), t("Record a harvest of any bee product. Quantities are as weighed by you.")) {
        FormPicker(
            t("Apiary"),
            apiaries.map { it.id to listOfNotNull(it.code.ifBlank { null }, it.name.ifBlank { null }).joinToString(" · ").ifBlank { it.id } },
            effectiveApiary,
        ) { apiaryId = it }
        FormPicker(t("Product"), products.map { it.value to it.label }, effectiveProduct) { product = it }
        if (effectiveProduct == "OTHER") {
            FormInput(t("If other, which product?"), other, KeyboardType.Text, t("Name the product")) { other = it }
        }
        FormInput(t("Harvest date"), date, KeyboardType.Text, "YYYY-MM-DD") { date = it }
        FormInput(t("Hives harvested"), hives, KeyboardType.Text, t("Hive codes or a count, as you record them.")) { hives = it }
        FormInput(t("Quantity") + " (${if (grams) "g" else "kg"})", qty, KeyboardType.Decimal, "e.g. ${if (grams) "35" else "12.5"}") { qty = it }
        if (honey) {
            FormInput(t("Honey moisture %") + " (" + t("if measured") + ")", moisture, KeyboardType.Decimal, "e.g. 18") { moisture = it }
            FormInput(t("Brix") + " (°Bx, " + t("if measured") + ")", brix, KeyboardType.Decimal, "e.g. 80") { brix = it }
        }
        FormInput(t("Other quality notes"), quality, KeyboardType.Text, "") { quality = it }
        FormInput(t("Lot or batch reference") + " (" + t("optional") + ")", lot, KeyboardType.Text, "") { lot = it }
        FormPicker(t("Use or destination"), destinations.map { it.value to it.label }, effectiveDestination) { destination = it }
        if (effectiveDestination == "COOP") {
            FormInput(t("Reception or delivery reference"), reference, KeyboardType.Text, "e.g. RL-2026-0211") { reference = it }
        }
        error?.let { Text(it, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFB42323)) }
        notice?.let { DashMuted(it) }
        DashButton(if (saving) t("Saving…") else t("Save harvest"), enabled = !saving) {
            val qtyNum = qty.replace(",", ".").trim().toDoubleOrNull()
            if (effectiveApiary.isBlank()) {
                error = t("Choose an apiary.")
                return@DashButton
            }
            if (qtyNum == null || qtyNum <= 0) {
                error = t("Enter the quantity harvested.")
                return@DashButton
            }
            if (effectiveProduct == "OTHER" && other.isBlank()) {
                error = t("Name the product.")
                return@DashButton
            }
            if (effectiveDestination == "COOP" && reference.isBlank()) {
                error = t("Enter the reception or delivery reference.")
                return@DashButton
            }
            error = null
            val body = LogHarvestDto(
                product = effectiveProduct,
                productOther = other.trim().ifBlank { null }.takeIf { effectiveProduct == "OTHER" },
                harvestedOn = date.trim(),
                hives = hives.trim().ifBlank { null },
                quantityKg = if (grams) qtyNum / 1000 else qtyNum,
                moisturePct = moisture.trim().toDoubleOrNull().takeIf { honey },
                brix = brix.trim().toDoubleOrNull().takeIf { honey },
                quality = quality.trim().ifBlank { null },
                lot = lot.trim().ifBlank { null },
                destination = effectiveDestination,
                reference = reference.trim().ifBlank { null },
            )
            saving = true
            error = null
            notice = null
            scope.launch {
                try {
                    save(effectiveApiary, body)
                    notice = t("Harvest saved.")
                    qty = ""; hives = ""; other = ""; moisture = ""; brix = ""; quality = ""; lot = ""; reference = ""
                    date = beeToday()
                    onSaved()
                } catch (e: ResponseException) {
                    when (e.response.status.value) {
                        401 -> onSessionEnded()
                        403 -> error = t("Your account cannot log a harvest on this apiary.")
                        else -> error = t("Could not save. Check the details and try again.")
                    }
                } catch (e: IOException) {
                    error = t("No connection. Try again when you are online.")
                } catch (e: SerializationException) {
                    error = t("The server sent an answer the app does not understand.")
                } finally {
                    saving = false
                }
            }
        }
    }
}

@Composable
private fun HarvestRow(
    harvest: BeeHarvestDto,
    destinations: List<BeeOptionDto>,
    onUse: suspend (UseHarvestDto) -> BeeHarvestDto,
    onCorrect: suspend (CorrectHarvestDto) -> BeeHarvestDto,
    onSaved: () -> Unit,
    onSessionEnded: () -> Unit,
) {
    var open by remember(harvest.id) { mutableStateOf<String?>(null) }
    val grams = harvest.product == "ROYAL_JELLY"
    val qtyText = if (grams) "${dashDecimal(harvest.quantityKg * 1000)} g" else "${dashDecimal(harvest.quantityKg)} kg"

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(harvest.code.ifBlank { null }, harvest.apiaryCode).joinToString(" · ").ifBlank { t(harvest.product) },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = D3Ink,
                )
                DashMuted(listOfNotNull(t(harvest.product), harvest.harvestedOn, qtyText).joinToString(" · "))
            }
            DashBadge(t(harvest.destination), if (harvest.destination == "COOP") DashTone.OK else DashTone.PLAIN)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DashLink(t("Record use")) { open = if (open == "use") null else "use" }
            DashLink(t("Correct quantity")) { open = if (open == "fix") null else "fix" }
        }
        when (open) {
            "use" -> HarvestUseForm(destinations, onUse, onSaved, onSessionEnded, onClose = { open = null })
            "fix" -> HarvestFixForm(harvest, onCorrect, onSaved, onSessionEnded, onClose = { open = null })
        }
    }
}

@Composable
private fun HarvestUseForm(
    destinations: List<BeeOptionDto>,
    save: suspend (UseHarvestDto) -> BeeHarvestDto,
    onSaved: () -> Unit,
    onSessionEnded: () -> Unit,
    onClose: () -> Unit,
) {
    val coopFirst = destinations.filter { it.value != "MARKET" }
    var destination by remember { mutableStateOf(coopFirst.firstOrNull { it.value == "COOP" }?.value ?: coopFirst.firstOrNull()?.value.orEmpty()) }
    var reference by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(beeToday()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxWidth().background(Color(0xFFF4F4F5), RoundedCornerShape(8.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FormPicker(t("Use or destination"), coopFirst.map { it.value to it.label }, destination) { destination = it }
        if (destination == "COOP") {
            FormInput(t("Reception or delivery reference"), reference, KeyboardType.Text, "e.g. RL-2026-0211") { reference = it }
        }
        FormInput(t("Date"), date, KeyboardType.Text, "YYYY-MM-DD") { date = it }
        error?.let { Text(it, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFB42323)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashButton(if (saving) t("Saving…") else t("Save"), enabled = !saving) {
                if (destination == "COOP" && reference.isBlank()) {
                    error = t("Enter the reception or delivery reference.")
                    return@DashButton
                }
                error = null
                saving = true
                scope.launch {
                    try {
                        save(UseHarvestDto(destination, reference.trim().ifBlank { null }, date.trim()))
                        onSaved()
                        onClose()
                    } catch (e: ResponseException) {
                        if (e.response.status.value == 401) onSessionEnded() else error = t("Could not save. Try again later.")
                    } catch (e: IOException) {
                        error = t("No connection. Try again when you are online.")
                    } catch (e: SerializationException) {
                        error = t("The server sent an answer the app does not understand.")
                    } finally {
                        saving = false
                    }
                }
            }
            DashLink(t("Cancel"), onClose)
        }
    }
}

@Composable
private fun HarvestFixForm(
    harvest: BeeHarvestDto,
    save: suspend (CorrectHarvestDto) -> BeeHarvestDto,
    onSaved: () -> Unit,
    onSessionEnded: () -> Unit,
    onClose: () -> Unit,
) {
    val grams = harvest.product == "ROYAL_JELLY"
    var qty by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxWidth().background(Color(0xFFF4F4F5), RoundedCornerShape(8.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FormInput(t("Correct quantity") + " (${if (grams) "g" else "kg"})", qty, KeyboardType.Decimal, "") { qty = it }
        FormInput(t("Reason for the correction"), reason, KeyboardType.Text, "") { reason = it }
        error?.let { Text(it, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFB42323)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashButton(if (saving) t("Saving…") else t("Save correction"), enabled = !saving) {
                val qtyNum = qty.replace(",", ".").trim().toDoubleOrNull()
                if (qtyNum == null || qtyNum <= 0) {
                    error = t("Enter the correct quantity.")
                    return@DashButton
                }
                if (reason.isBlank()) {
                    error = t("Say why the quantity is being corrected.")
                    return@DashButton
                }
                error = null
                saving = true
                scope.launch {
                    try {
                        save(CorrectHarvestDto(if (grams) qtyNum / 1000 else qtyNum, reason.trim()))
                        onSaved()
                        onClose()
                    } catch (e: ResponseException) {
                        if (e.response.status.value == 401) onSessionEnded() else error = t("Could not save. Try again later.")
                    } catch (e: IOException) {
                        error = t("No connection. Try again when you are online.")
                    } catch (e: SerializationException) {
                        error = t("The server sent an answer the app does not understand.")
                    } finally {
                        saving = false
                    }
                }
            }
            DashLink(t("Cancel"), onClose)
        }
    }
}

// ---------- small form building blocks (this page's own, matching PigApp's RecordForm style) ----------

@Composable
private fun FormInput(label: String, value: String, keyboard: KeyboardType, placeholder: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(BorderStroke(1.dp, Color(0xFFD4D4D8)), RoundedCornerShape(8.dp))
                .background(Color.White)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, fontSize = 14.sp, color = Color(0xFFA1A1AA))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                textStyle = TextStyle(fontSize = 14.sp, color = D3Ink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FormPicker(label: String, options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
        if (options.isEmpty()) {
            DashMuted(t("Nothing to choose yet."))
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // A simple rotating choice: tap to move to the next option (no platform dropdown needed).
                val current = options.firstOrNull { it.first == value } ?: options.first()
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .border(BorderStroke(1.dp, D3Navy.copy(alpha = 0.4f)), RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .clickable {
                            val i = options.indexOfFirst { it.first == current.first }
                            onChange(options[(i + 1) % options.size].first)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(current.second, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                }
            }
            if (options.size > 1) DashMuted(t("Tap to choose the next option."))
        }
    }
}

/** Today's date in Kigali (UTC+2), YYYY-MM-DD, from the phone's clock. */
private fun beeToday(): String {
    val days = (currentTimestampMillis() + 2 * 3_600_000L).floorDiv(86_400_000L)
    val z = days + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
    return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}
