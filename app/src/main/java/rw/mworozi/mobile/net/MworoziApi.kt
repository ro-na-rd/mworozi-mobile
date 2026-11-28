package rw.mworozi.mobile.net

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** The API, relative to BuildConfig.API_BASE_URL (which ends in /api/v1/). */
interface MworoziApi {

    @GET("categories")
    suspend fun categories(): List<CategoryDto>

    @GET("categories/{category}/roles/{role}/questions")
    suspend fun questions(
        @Path("category") category: String,
        @Path("role") role: String,
    ): List<QuestionDto>

    @GET("options/{list}")
    suspend fun options(@Path("list") list: String): OptionListDto

    @GET("associations")
    suspend fun associations(@Query("category") category: String): List<AssociationDto>

    @GET("locations/provinces")
    suspend fun provinces(): List<AdminAreaDto>

    /** The areas one level down: the districts of a province, the sectors of a district, and so on. */
    @GET("locations/{id}/children")
    suspend fun children(@Path("id") id: Int): List<AdminAreaDto>

    /** The area's outline as a GeoJSON Feature. Its geometry is null when the area has no outline. */
    @GET("locations/{id}/boundary")
    suspend fun boundary(@Path("id") id: Int): kotlinx.serialization.json.JsonObject

    @GET("locations/locate")
    suspend fun locate(
        @Query("lat") lat: String,
        @Query("lng") lng: String,
    ): LocateDto

    /** Creates the user and their registration, and sets the session cookie. */
    @POST("registrations")
    suspend fun createRegistration(@Body body: CreateRegistrationDto): RegistrationResultDto

    /** Saves the registration on the server to finish later. */
    @PUT("registration-drafts")
    suspend fun saveDraft(@Body body: SaveDraftDto): Response<ResponseBody>

    /** The registration this person (signed in) saved. Empty body when there is none. */
    @GET("registration-drafts/mine")
    suspend fun myDraft(): Response<ResponseBody>

    /** Opens a registration saved by a new person, with the email and password they chose. */
    @POST("registration-drafts/open")
    suspend fun openDraft(@Body body: OpenDraftDto): Response<ResponseBody>

    @DELETE("registration-drafts/mine")
    suspend fun discardMyDraft(): Response<ResponseBody>

    /** Another registration for the signed-in person, in a new category or role. 401 when not signed in. */
    @POST("me/registrations")
    suspend fun addRegistration(@Body body: AddRegistrationDto): RegistrationResultDto

    @GET("registrations/{reference}")
    suspend fun registrationStatus(@Path("reference") reference: String): RegistrationResultDto

    /** 200 when signed in (the cookie is set); 202 when a second step is needed (see TwoStepDto). */
    @POST("auth/sign-in")
    suspend fun signIn(@Body body: SignInDto): Response<ResponseBody>

    @POST("auth/sign-in/verify")
    suspend fun verifySignIn(@Body body: VerifySignInDto): AuthUserDto

    /** The signed-in farmer's farms. Needs the session cookie: 401 when not signed in. */
    @GET("me/farms")
    suspend fun farms(): List<FarmDto>

    /** The poultry dashboard: the farm's batches and the numbers at the top. Poultry farms only. */
    @GET("me/farms/{farmId}/poultry")
    suspend fun poultryDashboard(@Path("farmId") farmId: String): PoultryDashboardDto

    /** Registers a new batch (placement of chicks) on a poultry farm. */
    @POST("me/farms/{farmId}/batches")
    suspend fun addBatch(@Path("farmId") farmId: String, @Body body: NewBatchDto): BatchDto

    @GET("me/farms/{farmId}/feed")
    suspend fun feed(@Path("farmId") farmId: String): FeedInventoryDto

    @GET("me/farms/{farmId}/sales")
    suspend fun sales(@Path("farmId") farmId: String): SalesDto

    @GET("me/farms/{farmId}/vaccinations")
    suspend fun vaccinations(@Path("farmId") farmId: String): List<BatchScheduleDto>

    @GET("me/farms/{farmId}/concerns")
    suspend fun concerns(@Path("farmId") farmId: String): List<HealthConcernDto>

    @GET("me/farms/{farmId}/vet-requests")
    suspend fun vetRequests(@Path("farmId") farmId: String): List<VetRequestDto>

    @GET("me/farms/{farmId}/quarterly")
    suspend fun quarterly(@Path("farmId") farmId: String): QuarterlyDto

    @GET("me/farms/{farmId}/eggs")
    suspend fun eggs(@Path("farmId") farmId: String): EggProductionDto

    @GET("me/farms/{farmId}/records")
    suspend fun farmRecords(@Path("farmId") farmId: String): List<FarmRecordDto>

    @POST("me/farms/{farmId}/records")
    suspend fun addRecord(@Path("farmId") farmId: String, @Body body: NewRecordDto): FarmRecordDto

    /** Finds the member by their number and emails them a code. 400 with a message when no member matches. */
    @POST("registrations/member-check")
    suspend fun memberCheck(@Body body: MemberCheckDto): Response<MemberCheckSentDto>

    /** Checks the code from the member's email. 200 with the token; 400 when the code is wrong or expired. */
    @POST("registrations/member-check/confirm")
    suspend fun memberCheckConfirm(@Body body: MemberCheckConfirmDto): Response<MemberCheckTokenDto>

    /** Sends a reset code to the account's email. 204 when accepted; 503 when codes cannot be sent. */
    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordDto): Response<ResponseBody>

    /** Sets a new password with the code. 204 on success; 400 when the code or the password is not accepted. */
    @POST("auth/reset-password")
    suspend fun resetPassword(@Body body: ResetPasswordDto): Response<ResponseBody>

    /** Chooses a new password. 204 on success; the raw response is read for its status code. */
    @POST("auth/change-password")
    suspend fun changePassword(@Body body: ChangePasswordDto): Response<ResponseBody>

    /** Who is signed in, and the role in use (adminRole is null for a farmer). 401 when not signed in. */
    @GET("auth/me")
    suspend fun me(): AuthMeDto

    /** Switches to another of the person's roles (for example another association they administer). Returns who is signed in now. */
    @POST("auth/switch-role")
    suspend fun switchRole(@Body body: SwitchRoleDto): AuthMeDto

    /**
     * An association's dashboard, for its administrators: the association in use (see switch-role). A system
     * administrator names the association to look into, read-only, with [association].
     */
    @GET("admin/association/overview")
    suspend fun associationOverview(
        @Query("months") months: Int = 12,
        @Query("association") association: String? = null,
    ): AssociationOverviewDto

    /** One list of the association's operations, e.g. broilers, slaughterhouses or beekeepers (an overview tile's page). */
    /** The association's anchor farmers. */
    @GET("admin/association/anchors")
    suspend fun associationAnchors(@Query("association") association: String? = null): List<AnchorFarmerDto>

    @GET("admin/association/sectors/{kind}")
    suspend fun sectorPage(@Path("kind") kind: String, @Query("association") association: String? = null): SectorPageDto

    /** The system administrator's dashboard, as on the web: administrators, what needs attention, the platform. */
    @GET("admin/platform")
    suspend fun platform(): PlatformOverviewDto

    /** The national organisations (RAB, MINAGRI…), for system administrators. */
    @GET("admin/organisations")
    suspend fun organisations(): List<OrganisationRowDto>

    /** Every association on the platform (system administrators). */
    @GET("admin/associations")
    suspend fun adminAssociations(): List<AdminAssociationRowDto>

    /** Registrations to review. status: SUBMITTED, APPROVED or REJECTED; null for all. Admins and associations only. */
    /** The full national ID, after the administrator's own password. Recorded in the audit trail on the server. */
    @POST("admin/members/{reference}/reveal-national-id")
    suspend fun revealNationalId(@Path("reference") reference: String, @Body body: RevealRequestDto): Response<RevealedDto>

    /** Adds one member by hand. 200 with the activation link; 400 with the reasons when a field has a problem. */
    @POST("admin/association/members")
    suspend fun addMember(@Body body: AddMemberDto, @Query("consent") consent: Boolean): Response<ImportResultDto>

    @GET("admin/members")
    suspend fun adminMembers(@Query("status") status: String?): List<MemberDto>

    @GET("admin/members/{reference}")
    suspend fun adminMember(@Path("reference") reference: String): MemberDetailDto

    // The decisions below answer with the raw response: the app reads the status code (409 = already decided),
    // so a body it does not need is never parsed.

    @POST("admin/members/{reference}/approve")
    suspend fun approveMember(@Path("reference") reference: String): Response<ResponseBody>

    @POST("admin/members/{reference}/reject")
    suspend fun rejectMember(@Path("reference") reference: String, @Body body: RejectMemberDto): Response<ResponseBody>

    /** Approves a farm added after the registration was approved. */
    @POST("admin/members/{reference}/sites/{siteId}/approve")
    suspend fun approveSite(@Path("reference") reference: String, @Path("siteId") siteId: String): Response<ResponseBody>

    @POST("admin/members/{reference}/sites/{siteId}/reject")
    suspend fun rejectSite(
        @Path("reference") reference: String,
        @Path("siteId") siteId: String,
        @Body body: RejectMemberDto,
    ): Response<ResponseBody>

    /** The numbers on the admin dashboard: the platform, or one association. */
    @GET("admin/dashboard")
    suspend fun dashboard(): DashboardDto

    /** A registration's account, farms and latest records (read only). */
    @GET("admin/members/{reference}/records")
    suspend fun memberRecords(@Path("reference") reference: String): MemberRecordsDto

    /** Invitations: all for system administrators, their association's for association administrators. */
    @GET("admin/invitations")
    suspend fun invitations(): List<InvitationDto>

    /** Administrators and their roles (system administrators only). */
    @GET("admin/administrators")
    suspend fun administrators(): List<AdministratorDto>
}
