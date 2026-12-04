package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable

// What the farmer dashboards read from the server: GET me/farms/{id}/piggery, me/farms/{id}/honey and
// me/apiculture/dashboard. Only the fields the dashboards show; every field has a default, so a newer server
// with more fields, or an older one with fewer, still reads.

/** GET me/farms/{farmId}/piggery: a pig farm's records (design D5l, breeding; and fattening). */
@Serializable
data class PigFarmDto(
    /** Today in Kigali, YYYY-MM-DD. */
    val today: String = "",
    val pens: List<PigPenDto> = emptyList(),
    /** Pigs on the farm now. */
    val herd: List<PigDto> = emptyList(),
    val services: List<PigServiceDto> = emptyList(),
    val vaccinations: List<PigVaccinationDto> = emptyList(),
    val deaths: List<PigDeathDto> = emptyList(),
    val concerns: List<PigConcernDto> = emptyList(),
    val alerts: List<PigAlertDto> = emptyList(),
    val moves: List<PigMoveDto> = emptyList(),
    val feedings: List<PigFeedingDto> = emptyList(),
    /** Feeds to choose from when recording feeding. */
    val feeds: List<String> = emptyList(),
)

@Serializable
data class PigFeedingDto(val id: String = "", val date: String = "", val pen: String? = null, val feed: String? = null, val kg: Double = 0.0)

@Serializable
data class PigPenDto(val id: String = "", val code: String? = null, val name: String = "", val use: String? = null, val capacity: Int = 0)

@Serializable
data class PigDto(
    val tag: String = "",
    /** Sow, Boar, Gilt, Piglet, Weaner, Grower, Finisher… */
    val category: String = "",
    val breed: String? = null,
    val sex: String? = null,
    val born: String? = null,
    /** Where the pig came from: born here, or bought from… */
    val source: String? = null,
    val pen: String? = null,
    val weight: Double? = null,
    val status: String? = null,
    /** Pregnant sows: the expected farrowing. */
    val due: String? = null,
)

@Serializable
data class PigServiceDto(
    val id: String = "",
    val sow: String = "",
    val date: String = "",
    val method: String? = null,
    val semen: String? = null,
    val expected: String? = null,
    val farrowed: String? = null,
    val born: Int? = null,
    val alive: Int? = null,
    /** Served, Not pregnant, Pregnant, Due to farrow, Farrowed. */
    val status: String = "",
)

@Serializable
data class PigVaccinationDto(
    val id: String = "",
    val name: String = "",
    val pen: String? = null,
    val who: String? = null,
    val due: String = "",
    val done: String? = null,
)

@Serializable
data class PigDeathDto(val id: String = "", val date: String = "", val pen: String? = null, val category: String = "", val cause: String? = null)

@Serializable
data class PigConcernDto(
    val id: String = "",
    val date: String = "",
    val tag: String? = null,
    val issue: String = "",
    val status: String = "",
    val vet: String? = null,
)

@Serializable
data class PigAlertDto(
    val id: String = "",
    val date: String = "",
    val type: String = "",
    val condition: String = "",
    val pen: String? = null,
    val pigs: Int = 0,
    val deaths: Int = 0,
    val status: String? = null,
)

@Serializable
data class PigMoveDto(
    val id: String = "",
    val date: String = "",
    /** Sale, Transfer, Bought in… */
    val type: String = "",
    val recipient: String? = null,
    val destination: String? = null,
    val pigs: Int = 0,
    /** Planned, In transit, Delivered, Cancelled. */
    val status: String = "",
)

/** GET me/farms/{siteId}/honey: a honey collector's or processor's business (designs D5g and D5h). */
@Serializable
data class HoneyBusinessDto(
    /** collector or processor. */
    val role: String = "",
    val name: String = "",
    val code: String? = null,
    val association: String? = null,
    val district: String? = null,
    val today: String = "",
    val collections: List<HoneyCollectionDto> = emptyList(),
    val lots: List<HoneyLotDto> = emptyList(),
    val deliveries: List<HoneyDeliveryDto> = emptyList(),
    val suppliers: List<HoneySupplierDto> = emptyList(),
    val intakes: List<HoneyIntakeDto> = emptyList(),
    val incoming: List<HoneyDeliveryDto> = emptyList(),
    val batches: List<HoneyBatchDto> = emptyList(),
    val sales: List<HoneySaleDto> = emptyList(),
    val alerts: List<HoneyAlertDto> = emptyList(),
)

@Serializable
data class HoneyCollectionDto(
    val id: String = "",
    val code: String? = null,
    val beekeeper: String = "",
    val place: String? = null,
    val product: String? = null,
    val kg: Double = 0.0,
    val moisture: Double? = null,
    /** AWAITING, ACCEPTED, HIGH_MOISTURE, REJECTED_MOISTURE, REJECTED_DIRTY. */
    val quality: String? = null,
    val collectedOn: String = "",
    val lotCode: String? = null,
)

@Serializable
data class HoneyLotDto(val id: String = "", val code: String? = null, val kg: Double = 0.0, val collections: Int = 0, val delivered: Double = 0.0, val madeOn: String? = null)

@Serializable
data class HoneyDeliveryDto(
    val id: String = "",
    val code: String? = null,
    val buyer: String? = null,
    val collector: String? = null,
    val kg: Double = 0.0,
    val dispatchedOn: String? = null,
    /** IN_TRANSIT or RECEIVED. */
    val status: String? = null,
)

@Serializable
data class HoneySupplierDto(val name: String = "", val place: String? = null, val collections: Int = 0, val honeyKg: Double = 0.0, val last: String? = null)

@Serializable
data class HoneyIntakeDto(
    val id: String = "",
    val code: String? = null,
    val supplier: String? = null,
    val kg: Double = 0.0,
    val moisture: Double? = null,
    /** AWAITING, ACCEPTED or REJECTED. */
    val test: String? = null,
    val receivedOn: String? = null,
    val left: Double = 0.0,
)

@Serializable
data class HoneyBatchDto(val id: String = "", val code: String? = null, val rawKg: Double = 0.0, val honeyKg: Double = 0.0, val processedOn: String? = null, val left: Double = 0.0)

@Serializable
data class HoneySaleDto(val id: String = "", val code: String? = null, val customer: String? = null, val kg: Double = 0.0, val soldOn: String? = null, val status: String? = null)

@Serializable
data class HoneyAlertDto(val id: String = "", val type: String? = null, val condition: String? = null, val noticedOn: String? = null, val status: String? = null)

/** GET me/apiculture/dashboard: a beekeeper's home (design D5c). */
@Serializable
data class BeeDashboardDto(
    val apiaries: Int = 0,
    val hives: Int = 0,
    val occupiedHives: Int = 0,
    val occupiedPct: Int = 0,
    val colonyHealthAlerts: Int = 0,
    val honeySeason: BeeHoneySeasonDto? = null,
    val alerts: List<BeeAlertDto> = emptyList(),
    val apiaryList: List<BeeApiaryDto> = emptyList(),
)

@Serializable
data class HoneyTraceDto(
    val code: String = "",
    val kind: String = "",
    val title: String = "",
    val steps: List<HoneyTraceStepDto> = emptyList(),
)

@Serializable
data class HoneyTraceStepDto(
    val date: String = "",
    val stage: String = "",
    val detail: String = "",
    val reference: String = "",
)

@Serializable
data class BeeHoneySeasonDto(val season: kotlinx.serialization.json.JsonElement? = null, val honeyKg: Double = 0.0, val harvests: Int = 0)

@Serializable
data class BeeAlertDto(
    val id: String = "",
    val apiaryCode: String? = null,
    val hiveCode: String? = null,
    val kind: String? = null,
    val title: String = "",
    val detail: String? = null,
    val dueOn: String? = null,
    val status: String? = null,
)

@Serializable
data class BeeApiaryDto(
    val id: String = "",
    val code: String? = null,
    val name: String = "",
    val location: String? = null,
    val status: String? = null,
    val hives: Int = 0,
    val modernHives: Int = 0,
    val traditionalHives: Int = 0,
    val occupiedHives: Int = 0,
    /** Occupied hives whose colony is weak or queenless. */
    val weakOrQueenless: Int = 0,
)
