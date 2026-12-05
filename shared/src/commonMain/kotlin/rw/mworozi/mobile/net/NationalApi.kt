package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath

// The national level's calls (GET/POST /national/...), for administrators with adminRole NATIONAL_ADMIN.
// [months] is 1, 3, 6 or 12, as the server accepts.

suspend fun MworoziHttpApi.nationalContext(): NationalContextDto = http.get(url("national/context")).body()

suspend fun MworoziHttpApi.nationalCounts(): NationalCountsDto = http.get(url("national/counts")).body()

suspend fun MworoziHttpApi.nationalDashboard(months: Int = 6): NationalDashboardDto =
    http.get(url("national/dashboard")) { parameter("months", months) }.body()

suspend fun MworoziHttpApi.nationalPulse(): NationalPulseDto = http.get(url("national/pulse")).body()

suspend fun MworoziHttpApi.nationalSector(category: String, months: Int = 6): NationalSectorDto =
    http.get(url("national/sectors/${category.encodeURLPath()}")) { parameter("months", months) }.body()

suspend fun MworoziHttpApi.nationalAssociations(): List<NationalAssociationDto> = http.get(url("national/associations")).body()

suspend fun MworoziHttpApi.nationalRegistrations(): NationalRegistrationsDto = http.get(url("national/registrations")).body()

suspend fun MworoziHttpApi.nationalApprove(reference: String, note: String?): NationalApplicantDto =
    nationalPost("national/registrations/${reference.encodeURLPath()}/approve", NationalNoteDto(note))

suspend fun MworoziHttpApi.nationalReject(reference: String, reason: String): NationalApplicantDto =
    nationalPost("national/registrations/${reference.encodeURLPath()}/reject", NationalReasonDto(reason))

suspend fun MworoziHttpApi.nationalRequestInfo(reference: String, message: String): NationalApplicantDto =
    nationalPost("national/registrations/${reference.encodeURLPath()}/request-info", NationalMessageDto(message))

suspend fun MworoziHttpApi.nationalForward(reference: String, association: String, note: String?): NationalApplicantDto =
    nationalPost("national/registrations/${reference.encodeURLPath()}/forward", NationalForwardDto(association, note))

suspend fun MworoziHttpApi.nationalFarmers(): NationalFarmersDto = http.get(url("national/farmers")).body()

suspend fun MworoziHttpApi.nationalSuspendFarmer(reference: String, reason: String): NationalFarmersDto =
    nationalPost("national/farmers/${reference.encodeURLPath()}/suspend", NationalReasonDto(reason))

suspend fun MworoziHttpApi.nationalReactivateFarmer(reference: String, note: String?): NationalFarmersDto =
    nationalPost("national/farmers/${reference.encodeURLPath()}/reactivate", NationalNoteDto(note))

suspend fun MworoziHttpApi.nationalMap(): NationalMapDto = http.get(url("national/map")).body()

suspend fun MworoziHttpApi.nationalHealth(months: Int = 6): NationalHealthDto =
    http.get(url("national/health")) { parameter("months", months) }.body()

suspend fun MworoziHttpApi.nationalServices(months: Int = 6): NationalServicesDto =
    http.get(url("national/services")) { parameter("months", months) }.body()

suspend fun MworoziHttpApi.nationalMovements(category: String, months: Int = 6): NationalMovementsDto =
    http.get(url("national/movements/${category.encodeURLPath()}")) { parameter("months", months) }.body()

suspend fun MworoziHttpApi.nationalBusinesses(months: Int = 6): NationalBusinessesDto =
    http.get(url("national/actors")) { parameter("months", months) }.body()

suspend fun MworoziHttpApi.nationalActivity(months: Int = 6): NationalActivityDto =
    http.get(url("national/activity")) { parameter("months", months) }.body()

private suspend inline fun <reified B, reified T> MworoziHttpApi.nationalPost(path: String, body: B): T =
    http.post(url(path)) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()
