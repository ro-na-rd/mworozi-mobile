package rw.mworozi.mobile.net

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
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

    @GET("locations/locate")
    suspend fun locate(
        @Query("lat") lat: String,
        @Query("lng") lng: String,
    ): LocateDto

    /** Creates the user and their registration, and sets the session cookie. */
    @POST("registrations")
    suspend fun createRegistration(@Body body: CreateRegistrationDto): RegistrationResultDto

    @GET("registrations/{reference}")
    suspend fun registrationStatus(@Path("reference") reference: String): RegistrationResultDto
}
