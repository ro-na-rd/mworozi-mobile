package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable

// The poultry dashboard, as GET /me/farms/{farmId}/poultry returns it (mirrors hooks/use-farms.ts on the web).

@Serializable
data class PoultryDashboardDto(
    val farm: FarmDto,
    val chicksOnFarm: Int = 0,
    val activeBatches: Int = 0,
    val dead: Int = 0,
    val placed: Int = 0,
    val mortalityRate: Double = 0.0,
    val batches: List<BatchDto> = emptyList(),
    val nextBatchCode: String? = null,
)

@Serializable
data class BatchDto(
    val id: String = "",
    /** e.g. BR-GCM-2026-019 */
    val code: String = "",
    val house: Int = 0,
    val houseName: String? = null,
    val placedOn: String = "",
    val chicksPlaced: Int = 0,
    val ageDays: Int = 0,
    val currentChicks: Int = 0,
    val mortality: Int = 0,
    val mortalityRate: Double = 0.0,
    val feedKg: Double = 0.0,
    val averageWeightKg: Double? = null,
    val sold: Int = 0,
    /** Layers: eggs collected. */
    val eggs: Int = 0,
    /** Layers: eggs per hen per day over the last 7 days, in %. */
    val layingRate: Double? = null,
    /** Set once the batch is closed (sold or finished). Active batches have none. */
    val closedOn: String? = null,
    /** Mortality above 5%. */
    val watch: Boolean = false,
    val production: String? = null,
)

/** Body of POST /me/farms/{farmId}/batches (the same fields the web sends). Null values are left out. */
@Serializable
data class NewBatchDto(
    val house: Int,
    val breed: String? = null,
    val chickSource: String? = null,
    /** Required by the server: the hatchery, supplier or import. */
    val hatchery: String,
    val sourceRef: String? = null,
    val hatchedOn: String? = null,
    val chicksPlaced: Int,
    val deadOnArrival: Int? = null,
    val placedOn: String,
)
