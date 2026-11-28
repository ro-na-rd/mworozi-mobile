package rw.mworozi.mobile.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Mirrors the API contract read from mworozi-backend (see docs/ANALYSIS.md). Optional API fields are nullable
// with defaults, so a field the server leaves out does not stop the app from reading the response.

@Serializable
data class CategoryDto(
    val code: String = "",
    val name: String = "",
    val description: String? = null,
    val roles: List<RoleDto>? = null,
)

@Serializable
data class RoleDto(
    val code: String = "",
    /** FARMER roles also give personal details (national ID, gender, date of birth, education, disability). */
    val type: String = "",
    val title: String = "",
    val description: String? = null,
)

@Serializable
data class OptionDto(
    val value: String = "",
    val label: String = "",
    val hint: String? = null,
)

@Serializable
data class OptionListDto(
    val name: String = "",
    val title: String = "",
    val description: String? = null,
    val options: List<OptionDto>? = null,
)

@Serializable
data class WhenDto(
    val key: String = "",
    val includes: String = "",
)

@Serializable
data class QuestionDto(
    val key: String = "",
    val label: String = "",
    /** number, text, choice or multi. */
    val type: String = "text",
    val required: Boolean = false,
    val hint: String? = null,
    val placeholder: String? = null,
    val optionList: String? = null,
    val options: List<OptionDto>? = null,
    /** Only asked when the answer to `when.key` includes `when.includes`. */
    @SerialName("when") val condition: WhenDto? = null,
    val group: String? = null,
)

@Serializable
data class AssociationDto(
    val code: String = "",
    val name: String = "",
)

@Serializable
data class AdminAreaDto(
    val id: Int = 0,
    val code: String? = null,
    val name: String = "",
    /** For example PROVINCE, DISTRICT, SECTOR, CELL, VILLAGE. */
    val level: String? = null,
    /** The centre point of the area, from the API. */
    val centre: LatLngDto? = null,
)

@Serializable
data class LatLngDto(val lat: Double, val lng: Double)

@Serializable
data class LocateDto(
    /** Province down to the village that contains the point (or the nearest one). */
    val path: List<AdminAreaDto>? = null,
    /** True when the point is inside the village outline. */
    val exact: Boolean = false,
)

@Serializable
data class PersonDto(
    val lastName: String,
    val firstName: String,
    val phone: String,
    val email: String,
    val nationalId: String? = null,
    val gender: String? = null,
    val dateOfBirth: String? = null,
    val educationLevel: String? = null,
    val hasDisability: Boolean? = null,
    val password: String,
)

@Serializable
data class MembershipDto(
    val isAssociationMember: Boolean,
    val association: String? = null,
    val otherAssociationName: String? = null,
    val associationMemberId: String? = null,
    val rdbRegistered: Boolean,
    val tin: String? = null,
    /** From the member check: the token that shows the membership number was verified. */
    val memberCheckToken: String? = null,
)

/** Finds a member by their number and asks for a code to be emailed to them. */
@Serializable
data class MemberCheckDto(val association: String, val memberId: String)

/** The member the code was sent to, with the name and address partly hidden. */
@Serializable
data class MemberCheckSentDto(val maskedName: String, val maskedEmail: String)

@Serializable
data class MemberCheckConfirmDto(val association: String, val memberId: String, val code: String)

/** Verified: the token goes with the registration, for 30 minutes. */
@Serializable
data class MemberCheckTokenDto(val token: String, val expiresInMinutes: Int)

@Serializable
data class SiteDto(
    val name: String,
    val villageId: Int,
    val upi: String? = null,
    val latitude: Double,
    val longitude: Double,
    val answers: JsonObject,
)

/** Someone who records for the farmer (a data manager). Poultry farmers and beekeepers only. */
@Serializable
data class DataManagerDto(
    val name: String,
    val phone: String,
    val email: String,
    /** FAMILY, HIRED_HELPER, COOPERATIVE_ASSISTANT or OTHER. */
    val relationship: String,
    /** The access level of the category, e.g. DAILY_RECORDS (poultry) or VIEW_ONLY (apiculture). */
    val access: String,
    /** Positions in `sites` they record for (0 is the first). Empty: all of them. */
    val sites: List<Int>? = null,
)

@Serializable
data class CreateRegistrationDto(
    val category: String,
    val role: String,
    val person: PersonDto,
    val membership: MembershipDto,
    val sites: List<SiteDto>,
    val dataManagers: List<DataManagerDto>? = null,
    val declaration: Boolean,
    /** en or rw: the language the person registered in. */
    val language: String = "en",
)

/** Body of POST /me/registrations: another registration for a signed-in person. Personal details only if not on the account. */
@Serializable
data class AddRegistrationDto(
    val category: String,
    val role: String,
    val person: PersonalDetailsDto? = null,
    val membership: MembershipDto,
    val sites: List<SiteDto>,
    val dataManagers: List<DataManagerDto>? = null,
    val declaration: Boolean,
)

@Serializable
data class PersonalDetailsDto(
    val nationalId: String? = null,
    val gender: String? = null,
    val dateOfBirth: String? = null,
    val educationLevel: String? = null,
    val hasDisability: Boolean? = null,
)

/**
 * A registration as it waits in the phone's outbox. A site may still lack its village: the village is looked up
 * from the GPS point when the registration is sent, so a farmer can finish a site without a connection.
 */
@Serializable
data class QueuedRegistration(
    val category: String,
    val role: String,
    val person: PersonDto,
    val membership: MembershipDto,
    val sites: List<QueuedSite>,
    val dataManagers: List<DataManagerDto>? = null,
    val declaration: Boolean,
    /** True for another registration by a signed-in person (POST /me/registrations). */
    val addToAccount: Boolean = false,
    /** The language the person registered in: en or rw. */
    val language: String = "en",
)

@Serializable
data class QueuedSite(
    val name: String,
    val villageId: Int? = null,
    val upi: String? = null,
    val latitude: Double,
    val longitude: Double,
    val answers: JsonObject,
)

@Serializable
data class RegistrationResultDto(
    val reference: String = "",
    val status: String = "",
    val approver: String? = null,
    val category: String? = null,
    val role: String? = null,
    val submittedAt: String? = null,
)
