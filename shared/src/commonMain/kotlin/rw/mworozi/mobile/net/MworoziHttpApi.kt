package rw.mworozi.mobile.net

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * How the app reads and writes the server's JSON, on Android and iOS. Unknown fields are ignored; nulls are left
 * out of requests and defaults are written, as the API documents. The server writes null for an empty value (a pen
 * without a name, a vaccination without a due date, recorded on the web): it is read as the field's default, so one
 * empty value does not stop the whole farm from loading.
 */
val MworoziJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

/** "https://mworozi.rw/api/v1/" → "mworozi.rw"; a local backend keeps its port ("10.0.2.2:4001"). */
fun serverNameOf(baseUrl: String): String =
    baseUrl.substringAfter("://").substringBefore('/').ifBlank { baseUrl }

/** Ktor API client shared by Android and iOS. The server session cookie is retained for this app session. */
class MworoziHttpApi(
    baseUrl: String,
    session: MworoziSessionCookie,
    json: Json = MworoziJson,
) {
    private val apiBase = baseUrl.trimEnd('/') + "/"

    /** The server this app talks to, as shown to people ("mworozi.rw"), so anyone can check which backend is in use. */
    val serverName: String = serverNameOf(apiBase)

    private val client = HttpClient(createPlatformHttpEngine()) {
        expectSuccess = true
        install(ContentNegotiation) { json(json) }
        install(sessionCookiePlugin(session))
    }

    suspend fun categories(): List<CategoryDto> = client.get(endpoint("categories")).body()

    suspend fun questions(category: String, role: String): List<QuestionDto> =
        client.get(endpoint("categories/$category/roles/$role/questions")).body()

    suspend fun options(list: String): OptionListDto = client.get(endpoint("options/$list")).body()

    suspend fun associations(category: String): List<AssociationDto> =
        client.get(endpoint("associations")) { parameter("category", category) }.body()

    suspend fun provinces(): List<AdminAreaDto> = client.get(endpoint("locations/provinces")).body()

    suspend fun children(id: Int): List<AdminAreaDto> =
        client.get(endpoint("locations/$id/children")).body()

    suspend fun locate(lat: Double, lng: Double): LocateDto =
        client.get(endpoint("locations/locate")) {
            parameter("lat", lat.toString())
            parameter("lng", lng.toString())
        }.body()

    suspend fun boundary(id: Int): kotlinx.serialization.json.JsonObject =
        client.get(endpoint("locations/$id/boundary")).body()

    suspend fun createRegistration(body: CreateRegistrationDto): RegistrationResultDto =
        client.post(endpoint("registrations")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun addRegistration(body: AddRegistrationDto): RegistrationResultDto =
        client.post(endpoint("me/registrations")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun signIn(body: SignInDto): ApiTextResponse {
        val response = client.post(endpoint("auth/sign-in")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        return ApiTextResponse(response.status.value, response.bodyAsText())
    }

    /** Sends a reset code to the account's email. Throws when the server refuses (for example 503: no email). */
    suspend fun forgotPassword(body: ForgotPasswordDto) {
        client.post(endpoint("auth/forgot-password")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** Sets a new password with the code from the email. */
    suspend fun resetPassword(body: ResetPasswordDto) {
        client.post(endpoint("auth/reset-password")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun verifySignIn(body: VerifySignInDto): AuthUserDto =
        client.post(endpoint("auth/sign-in/verify")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun farms(): List<FarmDto> = client.get(endpoint("me/farms")).body()

    /** A pig farm's records, for its dashboard. */
    suspend fun piggery(farmId: String): PigFarmDto = client.get(endpoint("me/farms/$farmId/piggery")).body()

    /**
     * Records on a pig farm: [path] is pig-records (feeding, death, treatment, vaccination, deworming, weighing) or
     * births. The answer is the farm with the record added.
     */
    suspend fun pigPost(farmId: String, path: String, body: kotlinx.serialization.json.JsonObject): PigFarmDto =
        client.post(endpoint("me/farms/$farmId/$path")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    /** A honey collector's or processor's business, for its dashboard. */
    suspend fun honeyBusiness(siteId: String): HoneyBusinessDto = client.get(endpoint("me/farms/$siteId/honey")).body()

    /** A beekeeper's home: apiaries, hives, the honey season and alerts. */
    suspend fun beeDashboard(): BeeDashboardDto = client.get(endpoint("me/apiculture/dashboard")).body()

    /** Follows a honey batch from the hive through processing to sale. */
    suspend fun honeyTrace(code: String): HoneyTraceDto =
        client.get(endpoint("me/apiculture/trace/${code.encodeURLPath()}")).body()

    /**
     * Another business's page (hatchery, feed-mill, slaughterhouse or provider), read as it comes: the dashboard
     * shows its lists and figures without a fixed shape.
     */
    suspend fun businessPage(siteId: String, kind: String): kotlinx.serialization.json.JsonObject =
        client.get(endpoint("me/farms/$siteId/$kind")).body()

    suspend fun registrationStatus(reference: String): RegistrationResultDto =
        client.get(endpoint("registrations/$reference")).body()

    suspend fun poultryDashboard(farmId: String): PoultryDashboardDto =
        client.get(endpoint("me/farms/$farmId/poultry")).body()

    suspend fun addBatch(farmId: String, body: NewBatchDto): BatchDto =
        client.post(endpoint("me/farms/$farmId/batches")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun farmRecords(farmId: String): List<FarmRecordDto> =
        client.get(endpoint("me/farms/$farmId/records")).body()

    suspend fun feed(farmId: String): FeedInventoryDto =
        client.get(endpoint("me/farms/$farmId/feed")).body()

    suspend fun sales(farmId: String): SalesDto =
        client.get(endpoint("me/farms/$farmId/sales")).body()

    suspend fun vaccinations(farmId: String): List<BatchScheduleDto> =
        client.get(endpoint("me/farms/$farmId/vaccinations")).body()

    suspend fun concerns(farmId: String): List<HealthConcernDto> =
        client.get(endpoint("me/farms/$farmId/concerns")).body()

    suspend fun vetRequests(farmId: String): List<VetRequestDto> =
        client.get(endpoint("me/farms/$farmId/vet-requests")).body()

    suspend fun quarterly(farmId: String): QuarterlyDto =
        client.get(endpoint("me/farms/$farmId/quarterly")).body()

    suspend fun eggs(farmId: String): EggProductionDto =
        client.get(endpoint("me/farms/$farmId/eggs")).body()

    suspend fun addRecord(farmId: String, body: NewRecordDto): FarmRecordDto =
        client.post(endpoint("me/farms/$farmId/records")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun saveDraft(body: SaveDraftDto): ApiTextResponse =
        client.put(endpoint("registration-drafts")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.asTextResponse()

    suspend fun myDraft(): ApiTextResponse = client.get(endpoint("registration-drafts/mine")).asTextResponse()

    suspend fun openDraft(body: OpenDraftDto): ApiTextResponse =
        client.post(endpoint("registration-drafts/open")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.asTextResponse()

    suspend fun discardMyDraft() =
        client.delete(endpoint("registration-drafts/mine")).asTextResponse()

    // ---------- administrators ----------

    /** Who is signed in and the role in use. `adminRole` is null for a farmer. */
    suspend fun me(): AuthMeDto = client.get(endpoint("auth/me")).body()

    /** Switches to another of the person's roles (for example another association they administer). */
    suspend fun switchRole(body: SwitchRoleDto): AuthMeDto =
        client.post(endpoint("auth/switch-role")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    /** The admin dashboard: the whole platform for system administrators, else the association in use. */
    suspend fun dashboard(): DashboardDto = client.get(endpoint("admin/dashboard")).body()

    /** Every association on the platform (system administrators). */
    // ---------- administrators' actions, the same calls the web makes ----------

    /** A registration, with the person, the farms and the decision. */
    suspend fun adminMember(reference: String): MemberDetailDto = client.get(endpoint("admin/members/$reference")).body()

    suspend fun adminMemberRecords(reference: String): MemberRecordsDto =
        client.get(endpoint("admin/members/$reference/records")).body()

    /** Approves a registration. Answers 409 when it was already decided. */
    suspend fun approveMember(reference: String) {
        client.post(endpoint("admin/members/$reference/approve"))
    }

    /** Rejects a registration with the reason the person is told. */
    suspend fun rejectMember(reference: String, note: String) {
        client.post(endpoint("admin/members/$reference/reject")) {
            contentType(ContentType.Application.Json)
            setBody(RejectMemberDto(note))
        }
    }

    /** Changes an association member's operational status (ACTIVE, SUSPENDED or REMOVED). */
    suspend fun changeMemberOperational(reference: String, body: OperationalChangeDto) {
        client.post(endpoint("admin/association/members/$reference/operational")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun associationMemberImportTemplate(): ByteArray =
        client.get(endpoint("admin/association/import/template")).body()

    suspend fun associationMemberImportCheck(fileName: String, bytes: ByteArray): AssociationImportCheckDto =
        client.submitFormWithBinaryData(
            url = endpoint("admin/association/import/check"),
            formData = excelFileForm(fileName, bytes),
        ).body()

    suspend fun importAssociationMembers(
        fileName: String,
        bytes: ByteArray,
        consent: Boolean,
    ): ImportResultDto =
        client.submitFormWithBinaryData(
            url = endpoint("admin/association/import"),
            formData = excelFileForm(fileName, bytes),
        ) {
            parameter("consent", consent)
        }.body()

    suspend fun recentAssociationMemberImports(): List<AssociationRecentImportDto> =
        client.get(endpoint("admin/association/import/recent")).body()

    suspend fun invitations(): List<InvitationDto> = client.get(endpoint("admin/invitations")).body()

    /**
     * Invites an administrator: [body] has firstName, lastName, phone, email, role (SYSTEM_ADMIN, NATIONAL_ADMIN or
     * ASSOCIATION_ADMIN), association (its code) or organisation, and access (ADMIN or VIEWER). The invitation is emailed.
     */
    suspend fun invite(body: kotlinx.serialization.json.JsonObject) {
        client.post(endpoint("admin/invitations")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun resendInvitation(id: String) {
        client.post(endpoint("admin/invitations/$id/resend"))
    }

    suspend fun revokeInvitation(id: String) {
        client.post(endpoint("admin/invitations/$id/revoke"))
    }

    suspend fun administrators(): List<AdministratorDto> = client.get(endpoint("admin/administrators")).body()

    suspend fun suspendAdministrator(id: String) {
        client.post(endpoint("admin/administrators/$id/suspend"))
    }

    suspend fun reactivateAdministrator(id: String) {
        client.post(endpoint("admin/administrators/$id/reactivate"))
    }

    /** The system administrator's dashboard, as on the web (GET /admin/platform). */
    suspend fun platform(): PlatformOverviewDto = client.get(endpoint("admin/platform")).body()

    suspend fun adminAssociations(): List<AdminAssociationRowDto> =
        client.get(endpoint("admin/associations")).body()

    suspend fun addAdminAssociation(body: AddAdminAssociationDto): AdminAssociationRowDto =
        client.post(endpoint("admin/associations")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun updateAdminAssociation(code: String, body: UpdateAdminAssociationDto): AdminAssociationRowDto =
        client.patch(endpoint("admin/associations/${code.encodeURLPath()}")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun deleteAdminAssociation(code: String) {
        client.delete(endpoint("admin/associations/${code.encodeURLPath()}"))
    }

    /**
     * An association's dashboard: the association in use (see [switchRole]). A system administrator names the
     * association to look into, read-only, with [association].
     */
    suspend fun associationOverview(association: String? = null, months: Int = 12): AssociationOverviewDto =
        client.get(endpoint("admin/association/overview")) {
            parameter("months", months)
            association?.let { parameter("association", it) }
        }.body()

    suspend fun associationVetRequests(): AssociationVetRequestsDto =
        client.get(endpoint("admin/association/vet-requests")).body()

    suspend fun associationVetCandidates(requestId: String): List<AssociationVetCandidateDto> =
        client.get(endpoint("admin/association/vet-requests/$requestId/vets")).body()

    suspend fun assignAssociationVet(requestId: String, body: AssignAssociationVetDto) {
        client.post(endpoint("admin/association/vet-requests/$requestId/proposals")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun associationTrainings(): List<AssociationTrainingDto> =
        client.get(endpoint("admin/association/trainings")).body()

    suspend fun scheduleAssociationTraining(body: NewAssociationTrainingDto): AssociationTrainingDto =
        client.post(endpoint("admin/association/trainings")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun associationTrainingDetail(trainingId: String): AssociationTrainingDetailDto =
        client.get(endpoint("admin/association/trainings/$trainingId")).body()

    suspend fun associationTrainingMembers(search: String): List<AssociationTrainingMemberDto> =
        client.get(endpoint("admin/members")) {
            parameter("status", "APPROVED")
            parameter("search", search)
        }.body()

    suspend fun registerAssociationTrainingMembers(
        trainingId: String,
        body: RegisterAssociationTrainingMembersDto,
    ): AssociationTrainingDetailDto =
        client.post(endpoint("admin/association/trainings/$trainingId/registrations")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun recordAssociationTrainingAttendance(
        trainingId: String,
        body: RecordAssociationTrainingAttendanceDto,
    ): AssociationTrainingDetailDto =
        client.post(endpoint("admin/association/trainings/$trainingId/attendance")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun cancelAssociationTraining(
        trainingId: String,
        body: CancelAssociationTrainingDto,
    ): AssociationTrainingDetailDto =
        client.post(endpoint("admin/association/trainings/$trainingId/cancel")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun associationCommunication(): AssociationCommunicationDto =
        client.get(endpoint("admin/association/communication")).body()

    suspend fun sendAssociationMessage(body: NewAssociationMessageDto): ApiTextResponse =
        client.post(endpoint("admin/association/messages")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.asTextResponse()

    suspend fun associationServices(): AssociationServicesDto =
        client.get(endpoint("admin/association/services")).body()

    suspend fun associationServiceDispatch(requestId: String): AssociationServiceDispatchDto =
        client.get(endpoint("admin/association/services/${requestId.encodeURLPath()}/vets")).body()

    suspend fun sendAssociationServiceRequest(
        requestId: String,
        body: AssociationServiceSendDto,
    ): AssociationServiceDispatchDto =
        client.post(endpoint("admin/association/services/${requestId.encodeURLPath()}/send")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun assignAssociationServiceRequest(
        requestId: String,
        body: AssociationServiceAssignDto,
    ): AssociationServiceDispatchDto =
        client.post(endpoint("admin/association/services/${requestId.encodeURLPath()}/assign")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun associationMaterials(): List<AssociationMaterialDto> =
        client.get(endpoint("admin/association/materials")).body()

    suspend fun shareAssociationMaterial(
        materialId: String,
        body: ShareAssociationMaterialDto,
    ): ApiTextResponse =
        client.post(endpoint("admin/association/materials/$materialId/share")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.asTextResponse()

    suspend fun pauseAssociationVet(vetId: String, body: PauseAssociationVetDto) {
        client.post(endpoint("admin/association/vets/$vetId/pause")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun resumeAssociationVet(vetId: String) {
        client.post(endpoint("admin/association/vets/$vetId/resume"))
    }

    suspend fun resendAssociationVetInvitation(vetId: String) {
        client.post(endpoint("admin/association/vets/$vetId/invitation"))
    }

    suspend fun addExistingAssociationVet(body: AddExistingAssociationVetDto) {
        client.post(endpoint("admin/association/vets/existing")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun adminReportRuns(): List<AdminReportRunDto> =
        client.get(endpoint("admin/reports/runs")).body()

    suspend fun generateAdminReport(body: GenerateAdminReportDto): AdminReportGenerationDto =
        client.post(endpoint("admin/reports/generate")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun markNotificationRead(id: String) {
        client.post(endpoint("me/notifications/$id/read"))
    }

    /** The association's anchor farmers. */
    suspend fun associationAnchors(association: String? = null): List<rw.mworozi.mobile.net.AnchorFarmerDto> =
        client.get(endpoint("admin/association/anchors")) {
            association?.let { parameter("association", it) }
        }.body()

    suspend fun anchorCandidates(query: String? = null): List<AnchorCandidateDto> =
        client.get(endpoint("admin/association/anchors/candidates")) {
            query?.takeIf { it.isNotBlank() }?.let { parameter("q", it) }
        }.body()

    suspend fun addAnchor(body: NewAnchorDto) {
        client.post(endpoint("admin/association/anchors")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun updateAnchorScope(userId: String, body: AnchorScopeDto) {
        client.put(endpoint("admin/association/anchors/$userId/scope")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun suspendAnchor(userId: String) {
        client.post(endpoint("admin/association/anchors/$userId/suspend"))
    }

    suspend fun reactivateAnchor(userId: String) {
        client.post(endpoint("admin/association/anchors/$userId/reactivate"))
    }

    suspend fun removeAnchor(userId: String) {
        client.delete(endpoint("admin/association/anchors/$userId"))
    }

    suspend fun associationUsers(): List<AssociationUserDto> =
        client.get(endpoint("admin/association/users")).body()

    suspend fun associationSettings(): AssociationSettingsDto =
        client.get(endpoint("admin/association/settings")).body()

    suspend fun addAssociationSettingOption(
        list: String,
        body: NewAssociationSettingOptionDto,
    ): AssociationSettingsDto =
        client.post(endpoint("admin/association/settings/lists/${list.encodeURLPath()}")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun changeAssociationSettingOption(
        list: String,
        value: String,
        body: ChangeAssociationSettingOptionDto,
    ): AssociationSettingsDto =
        client.patch(endpoint("admin/association/settings/lists/${list.encodeURLPath()}/${value.encodeURLPath()}")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun changeAssociationSettingRule(
        name: String,
        body: ChangeAssociationSettingRuleDto,
    ): AssociationSettingsDto =
        client.patch(endpoint("admin/association/settings/rules/${name.encodeURLPath()}")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun inviteAssociationUser(body: NewAssociationUserDto) {
        client.post(endpoint("admin/association/users")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun changeAssociationUserAccess(userId: String, access: String) {
        client.patch(endpoint("admin/association/users/$userId")) {
            contentType(ContentType.Application.Json)
            setBody(ChangeAssociationAccessDto(access))
        }
    }

    suspend fun removeAssociationUser(userId: String) {
        client.delete(endpoint("admin/association/users/$userId"))
    }

    /** One list of the association's operations, e.g. broilers, slaughterhouses or beekeepers (an overview tile's page). */
    suspend fun sectorPage(kind: String, association: String? = null): SectorPageDto =
        client.get(endpoint("admin/association/sectors/$kind")) {
            association?.let { parameter("association", it) }
        }.body()

    /** Registrations to review. status: SUBMITTED, APPROVED or REJECTED; null for all. */
    suspend fun adminMembers(status: String? = null): List<MemberDto> =
        client.get(endpoint("admin/members")) {
            status?.let { parameter("status", it) }
        }.body()

    fun close() {
        client.close()
    }

    private fun endpoint(path: String): String = apiBase + path

    /** The HTTP client, for calls declared as extension functions in other files (one file per feature area). */
    internal val http: HttpClient get() = client

    /** The full URL of an API [path] such as "national/dashboard", for those extension functions. */
    internal fun url(path: String): String = endpoint(path)

    private fun excelFileForm(fileName: String, bytes: ByteArray) = formData {
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            .replace("\"", "")
            .replace("\r", "")
            .replace("\n", "")
            .ifBlank { "members.xlsx" }
        append(
            "file",
            bytes,
            Headers.build {
                append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                append(HttpHeaders.ContentType, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
            },
        )
    }

    private suspend fun HttpResponse.asTextResponse() =
        ApiTextResponse(status.value, bodyAsText())
}

data class ApiTextResponse(val statusCode: Int, val body: String)
