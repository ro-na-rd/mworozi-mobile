package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

/**
 * The beekeeper's own apiaries, harvests and dropdown lists, and logging a harvest or its later use or correction
 * (GET/POST `/me/apiculture/...`, live on mworozi.rw). Mirrors the web's
 * features/farmer/components/apiculture/bee-api.ts (`Apiary`, `Harvest`, `BeeOption`, and the `harvest`,
 * `harvestUse` and `harvestFix` forms in bee-dialogs.tsx).
 */

/** One of the beekeeper's apiaries, as GET /me/apiculture/apiaries lists them. */
@Serializable
data class BeeApiaryOptionDto(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val location: String? = null,
    /** ACTIVE, LOW_OCCUPANCY, WAITING_APPROVAL or NOT_APPROVED; only the first two may log harvests. */
    val status: String = "",
    val hives: Int = 0,
    val modernHives: Int = 0,
    val traditionalHives: Int = 0,
    val occupiedHives: Int = 0,
    val occupiedPct: Int = 0,
    /** Occupied hives whose colony is weak or queenless, as last recorded. */
    val weakOrQueenless: Int = 0,
    val nextInspectionOn: String? = null,
)

/** One change in a harvest's history (a correction, a use recorded…). */
@Serializable
data class BeeHarvestHistoryItemDto(
    val on: String? = null,
    val event: String = "",
    val detail: String? = null,
    val by: String? = null,
)

/** One harvest, as GET /me/apiculture/harvests lists them, or as logging one returns it. */
@Serializable
data class BeeHarvestDto(
    val id: String = "",
    val code: String = "",
    val apiaryId: String = "",
    val apiaryCode: String? = null,
    /** HONEY, ROYAL_JELLY, BEESWAX, PROPOLIS, POLLEN or OTHER. */
    val product: String = "",
    val harvestedOn: String = "",
    /** Always in kg, even for royal jelly (logged in grams on the form, converted before sending). */
    val quantityKg: Double = 0.0,
    val hives: String? = null,
    val quality: String? = null,
    val lot: String? = null,
    /** STORED, COOP, HOUSEHOLD, MARKET or OTHER. */
    val destination: String = "",
    val destinationNote: String? = null,
    val recordedBy: String? = null,
    val productOther: String? = null,
    val moisturePct: Double? = null,
    val brix: Double? = null,
    val colour: String? = null,
    val usedOn: String? = null,
    val reference: String? = null,
    val history: List<BeeHarvestHistoryItemDto> = emptyList(),
)

/** One option of a beekeeping dropdown list, as the beekeeper's association keeps it. */
@Serializable
data class BeeOptionDto(
    val value: String = "",
    val label: String = "",
    /** A swatch colour, for honey colours. */
    val colour: String? = null,
    val hint: String? = null,
)

/** The body of POST /me/apiculture/apiaries/{apiaryId}/harvests. */
@Serializable
data class LogHarvestDto(
    val product: String,
    val productOther: String? = null,
    val harvestedOn: String,
    val hives: String? = null,
    /** In kg; royal jelly is weighed in grams on the form and converted to kg before sending. */
    val quantityKg: Double? = null,
    val moisturePct: Double? = null,
    val brix: Double? = null,
    val quality: String? = null,
    val lot: String? = null,
    val destination: String,
    val reference: String? = null,
)

/** The body of POST /me/apiculture/harvests/{id}/use. */
@Serializable
data class UseHarvestDto(val destination: String, val reference: String? = null, val usedOn: String)

/** The body of POST /me/apiculture/harvests/{id}/correction; the old quantity stays in the harvest's history. */
@Serializable
data class CorrectHarvestDto(val quantityKg: Double, val reason: String)

/** The beekeeper's apiaries (GET /me/apiculture/apiaries). */
suspend fun MworoziHttpApi.apiaries(): List<BeeApiaryOptionDto> = http.get(url("me/apiculture/apiaries")).body()

/** The beekeeper's harvests, across every apiary (GET /me/apiculture/harvests). */
suspend fun MworoziHttpApi.harvests(): List<BeeHarvestDto> = http.get(url("me/apiculture/harvests")).body()

/** The beekeeping forms' dropdown lists (bee-harvest-products, bee-harvest-destinations, honey-colours…), by key. */
suspend fun MworoziHttpApi.beeLists(): Map<String, List<BeeOptionDto>> = http.get(url("me/apiculture/lists")).body()

/** Logs a harvest of any bee product on one apiary. */
suspend fun MworoziHttpApi.logHarvest(apiaryId: String, body: LogHarvestDto): BeeHarvestDto =
    http.post(url("me/apiculture/apiaries/${apiaryId.encodeURLPath()}/harvests")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Records where a harvest went (stored, delivered to the cooperative, kept for household use…). */
suspend fun MworoziHttpApi.useHarvest(harvestId: String, body: UseHarvestDto): BeeHarvestDto =
    http.post(url("me/apiculture/harvests/${harvestId.encodeURLPath()}/use")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Corrects a harvest's recorded quantity; the old value stays in the harvest's history. */
suspend fun MworoziHttpApi.correctHarvest(harvestId: String, body: CorrectHarvestDto): BeeHarvestDto =
    http.post(url("me/apiculture/harvests/${harvestId.encodeURLPath()}/correction")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()
