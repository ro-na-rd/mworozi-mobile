package rw.mworozi.mobile.ui

import kotlinx.serialization.json.JsonElement
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.OptionDto
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.RoleDto

enum class Step(val title: String) {
    ROLE("Category and role"),
    ABOUT("About you"),
    SITES("Farms or sites"),
    REVIEW("Review and send"),
}

data class PersonForm(
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val email: String = "",
    val password: String = "",
    val nationalId: String = "",
    /** FEMALE or MALE, as the API expects. */
    val gender: String? = null,
    /** YYYY-MM-DD. */
    val dateOfBirth: String = "",
    val educationLevel: String? = null,
    val hasDisability: Boolean? = null,
)

data class MembershipForm(
    val isMember: Boolean? = null,
    /** The association's code, from the list on the web or the API. */
    val associationCode: String = "",
    val memberId: String = "",
    val rdbRegistered: Boolean? = null,
    val tin: String = "",
)

data class SiteForm(
    val name: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** Filled from the GPS point when the phone is online. Otherwise it is looked up when the registration is sent. */
    val village: AdminAreaDto? = null,
    val villageIsExact: Boolean = false,
    val upi: String = "",
    val answers: Map<String, JsonElement> = emptyMap(),
)

data class RegistrationUiState(
    val step: Step = Step.ROLE,
    val categories: List<CategoryDto> = emptyList(),
    val loadingReference: Boolean = false,
    val referenceError: String? = null,
    val category: CategoryDto? = null,
    val role: RoleDto? = null,
    val questions: List<QuestionDto> = emptyList(),
    val associations: List<AssociationDto> = emptyList(),
    val educationOptions: List<OptionDto> = emptyList(),
    val person: PersonForm = PersonForm(),
    val membership: MembershipForm = MembershipForm(),
    val sites: List<SiteForm> = listOf(SiteForm()),
    val declaration: Boolean = false,
    /** Problems with the current step. Shown under the form. */
    val problems: List<String> = emptyList(),
    val locateMessage: String? = null,
    val submitted: Boolean = false,
) {
    val isFarmer: Boolean get() = role?.type == "FARMER"
}
