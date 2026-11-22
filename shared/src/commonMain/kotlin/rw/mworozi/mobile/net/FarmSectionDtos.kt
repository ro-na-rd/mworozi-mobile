package rw.mworozi.mobile.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Sales, vaccinations, health concerns, vet requests and quarterly reports, as the live API returns them.

@Serializable
data class SalesDto(
    /** Layers only: eggs collected, broken and sold; null on broiler farms. */
    val eggsCollected: Int? = null,
    val eggsBroken: Int? = null,
    val traysSold: Double = 0.0,
    val traysInStore: Double = 0.0,
    val eggsInStock: Int? = null,
    val sales: List<SaleDto> = emptyList(),
)

@Serializable
data class SaleDto(
    val id: String = "",
    val code: String = "",
    val batchCode: String? = null,
    val customer: String = "",
    val customerType: String? = null,
    val place: String? = null,
    val kg: Double = 0.0,
    val soldOn: String = "",
    /** DISPATCHED or DELIVERED. */
    val status: String = "",
)

@Serializable
data class BatchScheduleDto(
    val batchId: String = "",
    val batchCode: String = "",
    val house: Int? = null,
    val houseName: String? = null,
    val placedOn: String = "",
    val doses: List<ScheduledDoseDto> = emptyList(),
)

@Serializable
data class ScheduledDoseDto(
    val key: String = "",
    val name: String = "",
    /** When in the cycle, and how it is given, e.g. "Day 14 · drinking water". */
    @SerialName("when") val whenText: String = "",
    val due: String = "",
    val givenOn: String? = null,
    /** GIVEN, OVERDUE, DUE (within 7 days) or UPCOMING. */
    val status: String = "",
)

@Serializable
data class HealthConcernDto(
    val id: String = "",
    val concern: String = "",
    val batchCode: String? = null,
    val house: Int? = null,
    val houseName: String? = null,
    val noticedOn: String = "",
    val birdsAffected: Int = 0,
    val details: String? = null,
    /** NOT_CONFIRMED, VET_REVIEW, MANAGED or CONFIRMED. */
    val status: String = "",
    val outcome: String? = null,
)

@Serializable
data class VetRequestDto(
    val id: String = "",
    val code: String = "",
    val reason: String = "",
    /** TODAY, THREE_DAYS or THIS_WEEK. */
    val urgency: String = "",
    val batchCode: String? = null,
    val preferredOn: String? = null,
    val details: String? = null,
    /** NEW, ASSIGNED, IN_PROGRESS, COMPLETED or CANCELLED. */
    val status: String = "",
    val vetName: String? = null,
    val chosenVetName: String? = null,
    val waitingForChosen: Boolean = false,
    val outcome: String? = null,
)

@Serializable
data class QuarterlyDto(
    val year: Int = 0,
    val quarter: Int = 0,
    /** e.g. Jul–Sep 2026. */
    val label: String = "",
    /** DRAFT or SUBMITTED. */
    val status: String = "",
    val submittedAt: String? = null,
    val comment: String? = null,
    val indicators: List<IndicatorDto> = emptyList(),
    val batches: List<QuarterBatchDto> = emptyList(),
)

@Serializable
data class IndicatorDto(
    val key: String = "",
    val label: String = "",
    val value: Double? = null,
    /** Counted from the farm's records; null when there is nothing to count from. */
    val counted: Double? = null,
    /** The farmer changed the figure. */
    val changed: Boolean = false,
)

@Serializable
data class QuarterBatchDto(
    val code: String = "",
    val placedOn: String = "",
    val chicks: Int = 0,
)
