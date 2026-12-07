package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

// A farmer's own vet-visit requests, for one farm (pig, poultry or apiary): asking for a vet, choosing one offered
// by the association, cancelling, and rating a visit once it is done. Matches the web's farmer "vet visits" pages
// (features/farmer/components/vets) and hooks/use-farms.ts' useFarmsVetRequests/useRequestVet(s)/useChooseVetAgain/
// useCancelVetRequest/useRateVisit. This is the farmer's side; AssociationVetRequestsPage.kt is the association's.

/** One of the farmer's vet-visit requests, newest first (GET /me/farms/{id}/vet-requests). */
@Serializable
data class FarmerVetRequestDto(
    val id: String = "",
    /** e.g. SR-2026-00042. */
    val code: String = "",
    val reason: String = "",
    /** TODAY, THREE_DAYS or THIS_WEEK. */
    val urgency: String = "",
    val batchCode: String? = null,
    val preferredOn: String? = null,
    val details: String = "",
    val phone: String? = null,
    /** NEW, ASSIGNED, IN_PROGRESS, COMPLETED or CANCELLED. */
    val status: String = "",
    val createdAt: String = "",
    /** The vet who took it, and their phone when they share it. */
    val vetName: String? = null,
    val vetPhone: String? = null,
    /** The vet the farmer chose, still to answer. */
    val chosenVetName: String? = null,
    /** Still with the chosen vet: it comes back to the farmer if they do not answer in time. */
    val waitingForChosen: Boolean = false,
    val outcome: String? = null,
    val followUpOn: String? = null,
    val completedAt: String? = null,
    val rating: Int? = null,
    val ratingNote: String? = null,
    /** A request, a booking of a vet's slot, or a follow-up visit. */
    val kind: String? = null,
    /** The day (and time) the vet plans to come. */
    val plannedOn: String? = null,
    val plannedAt: String? = null,
    /** A booking's slot, e.g. "2026-11-28T08:00". */
    val slotStart: String? = null,
    val slotEnd: String? = null,
    val followUpOf: String? = null,
    val followUpCode: String? = null,
    /** FARMER, VET or MWOROZI. */
    val cancelledBy: String? = null,
    val cancelReason: String? = null,
    /** Why the vet the farmer chose could not come, and who it was. */
    val declineReason: String? = null,
    val declinedBy: String? = null,
    /**
     * Open and not taken: waiting for the chosen vet to answer (VET), for the association to propose vets
     * (ASSOCIATION), for the farmer to choose a vet (YOU), or for any vet of the area (AREA).
     */
    val waitingFor: String? = null,
    /** Vets the association proposed that the farmer can still choose. */
    val proposals: Int = 0,
)

/** What a new request needs (POST /me/farms/{id}/vet-requests, or with farmIds across several farms). */
@Serializable
data class NewVetRequestDto(
    val reason: String = "",
    /** TODAY, THREE_DAYS or THIS_WEEK. */
    val urgency: String = "THREE_DAYS",
    val details: String = "",
    /** The vet chosen; none passes it to the farm's association, which proposes vets. */
    val vetId: String? = null,
    /** A booking (one farm only): the start of one of the chosen vet's open slots, e.g. "2026-11-28T08:00". */
    val slotStart: String? = null,
)

/** A new request for several farms at once (one request each), to the same vet or the association (POST /me/farms/vet-requests). */
@Serializable
data class NewVetRequestForFarmsDto(
    val farmIds: List<String> = emptyList(),
    val reason: String = "",
    val urgency: String = "THREE_DAYS",
    val details: String = "",
    val vetId: String? = null,
    val slotStart: String? = null,
)

@Serializable
internal data class ChooseVetAgainDto(val vetId: String? = null, val slotStart: String? = null)

@Serializable
internal data class CancelVetRequestDto(val reason: String? = null)

@Serializable
internal data class RateVetVisitDto(val stars: Int = 0, val note: String? = null)

/** One of a vet's open 2-hour slots (date "2026-11-28", start/end "08:00:00"). */
@Serializable
data class VetOpenSlotDto(
    val date: String = "",
    val start: String = "",
    val end: String = "",
    val status: String = "OPEN",
)

/** A vet near a farm, for choosing who comes (GET /me/farms/{id}/vets). */
@Serializable
data class FarmVetDto(
    val id: String = "",
    val name: String = "",
    val photo: String? = null,
    /** DOCTOR, TECHNICIAN or LIVESTOCK_SPECIALIST. */
    val category: String = "",
    /** MANDATE_COMPANY, GOVERNMENT or PRIVATE_PRACTICE. */
    val worksFor: String? = null,
    val employer: String? = null,
    /** A company holding the district's Veterinary Sanitary Mandate. */
    val mandated: Boolean = false,
    /** Metres from the farm to the nearest area they work in; 0 when the farm is inside one. */
    val distanceMetres: Int = 0,
    val areaName: String? = null,
    /** DISTRICT, SECTOR, CELL or VILLAGE. */
    val areaLevel: String? = null,
    val areaWithin: String? = null,
    val valueChains: List<String> = emptyList(),
    /** AVAILABLE or BUSY. Vets away are not listed. */
    val availability: String = "",
    val availableUntil: String? = null,
    val availabilityNote: String? = null,
    val phone: String? = null,
    val acceptsWithinMinutes: Int? = null,
    val visitsThisMonth: Int = 0,
    val rating: Double? = null,
    val ratings: Int = 0,
    /** Farmers can book one of their open 2-hour slots. */
    val takesBookings: Boolean = false,
    /** Their open slots over the next 14 days, soonest first; empty when they do not take bookings. */
    val slots: List<VetOpenSlotDto> = emptyList(),
    /** With a request: the farm's association assigned them to it (for that request only). */
    val proposed: Boolean = false,
)

/** One reason a farm can ask a vet for (GET /me/farms/{id}/vet-reasons). */
@Serializable
data class VetReasonDto(val value: String = "", val label: String = "")

/** The farm's vet-visit requests, newest first. */
suspend fun MworoziHttpApi.farmVetRequests(farmId: String): List<FarmerVetRequestDto> =
    http.get(url("me/farms/${farmId.encodeURLPath()}/vet-requests")).body()

/** Requests a vet for this one farm. */
suspend fun MworoziHttpApi.requestVet(farmId: String, body: NewVetRequestDto): FarmerVetRequestDto =
    http.post(url("me/farms/${farmId.encodeURLPath()}/vet-requests")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/** Requests a vet for several farms or apiaries at once: one request each, to the same vet or the association. */
suspend fun MworoziHttpApi.requestVetForFarms(body: NewVetRequestForFarmsDto): List<FarmerVetRequestDto> =
    http.post(url("me/farms/vet-requests")) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

/**
 * The vets near a farm, to choose who comes; with [requestId], also those its association proposed, without those
 * who declined it.
 */
suspend fun MworoziHttpApi.farmVets(farmId: String, requestId: String? = null): List<FarmVetDto> =
    http.get(url("me/farms/${farmId.encodeURLPath()}/vets")) {
        requestId?.let { parameter("request", it) }
    }.body()

/** The reasons this farm can ask a vet for. */
suspend fun MworoziHttpApi.vetReasons(farmId: String): List<VetReasonDto> =
    http.get(url("me/farms/${farmId.encodeURLPath()}/vet-reasons")).body()

/** Choosing a vet again for a request back with the farmer (or, with no vet, asking the association to find one). */
suspend fun MworoziHttpApi.chooseVetAgain(farmId: String, requestId: String, vetId: String?, slotStart: String?) {
    http.post(url("me/farms/${farmId.encodeURLPath()}/vet-requests/${requestId.encodeURLPath()}/vet")) {
        contentType(ContentType.Application.Json)
        setBody(ChooseVetAgainDto(vetId, slotStart))
    }
}

/** Cancelling a request or booking before the visit starts; the vet is told. */
suspend fun MworoziHttpApi.cancelVetRequest(farmId: String, requestId: String, reason: String?) {
    http.post(url("me/farms/${farmId.encodeURLPath()}/vet-requests/${requestId.encodeURLPath()}/cancel")) {
        contentType(ContentType.Application.Json)
        setBody(CancelVetRequestDto(reason?.trim()?.ifBlank { null }))
    }
}

/** Rating a vet's visit once it is recorded. */
suspend fun MworoziHttpApi.rateVetVisit(farmId: String, requestId: String, stars: Int, note: String?) {
    http.post(url("me/farms/${farmId.encodeURLPath()}/vet-requests/${requestId.encodeURLPath()}/rating")) {
        contentType(ContentType.Application.Json)
        setBody(RateVetVisitDto(stars, note?.trim()?.ifBlank { null }))
    }
}
