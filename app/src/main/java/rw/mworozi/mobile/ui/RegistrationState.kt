package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t

import kotlinx.serialization.json.JsonElement
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.OptionDto
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.RoleDto

enum class Step(val title: String) {
    ROLE(t("Category and role")),
    ABOUT("About you"),
    SITES(t("Farms or sites")),
    REVIEW(t("Review and send")),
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

/** A data manager added on the review step (poultry farmers and beekeepers). */
data class HelperForm(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    /** FAMILY, HIRED_HELPER, COOPERATIVE_ASSISTANT or OTHER. */
    val relationship: String = "HIRED_HELPER",
    /** An access level of the category, e.g. DAILY_RECORDS. */
    val access: String = "",
    /** Positions in the sites list they record for. Empty: all of them. */
    val sites: Set<Int> = emptySet(),
)

/** The village browser: the path chosen so far (province → … → cell) and the areas to pick from next. */
data class VillageBrowser(
    val site: Int,
    val path: List<AdminAreaDto> = emptyList(),
    val options: List<AdminAreaDto> = emptyList(),
    val loading: Boolean = false,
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
    val helpers: List<HelperForm> = emptyList(),
    /** True when the person is already signed in: their account details are not asked again. */
    val signedIn: Boolean = false,
    val browser: VillageBrowser? = null,
    /** A short message about saving or opening a registration for later. */
    val notice: String? = null,
    /** Problems with the current step. Shown under the form. */
    val problems: List<String> = emptyList(),
    val locateMessage: String? = null,
    val submitted: Boolean = false,
) {
    val isFarmer: Boolean get() = role?.type == "FARMER"

    /** Poultry farmers and beekeepers can add data managers (as on the web). */
    val supportsDataManagers: Boolean get() = isFarmer && category?.code in DATA_MANAGER_ACCESS.keys
}

/** Who a data manager is, as the web labels it. */
val RELATIONSHIP_LABELS: List<Pair<String, String>> = listOf(
    "FAMILY" to t("Family member"),
    "HIRED_HELPER" to t("Hired helper"),
    "COOPERATIVE_ASSISTANT" to t("Cooperative assistant"),
    "OTHER" to "Other",
)

/** What a data manager can record, by category code (the same levels as the web's registration). */
val DATA_MANAGER_ACCESS: Map<String, List<Pair<String, String>>> = mapOf(
    "poultry" to listOf(
        "DAILY_RECORDS" to t("Daily records only"),
        "DAILY_FEED_HEALTH" to t("Daily records, feed and health"),
        "ALL_RECORDS" to t("All records, including sales"),
    ),
    "apiculture" to listOf(
        "INSPECTIONS_AND_HARVESTS" to t("Inspections and harvests"),
        "INSPECTIONS" to t("Inspections only"),
        "HARVESTS" to t("Harvests only"),
        "VIEW_ONLY" to t("View only"),
    ),
)
