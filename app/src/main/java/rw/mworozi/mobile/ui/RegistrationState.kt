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
    /** "Type it again": must match the password. Not sent to the server. */
    val passwordAgain: String = "",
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

/**
 * The member check: the member is found by their number, a code is emailed to them, and the code gives a token that
 * the registration carries. [number] is the membership number the check is about (upper case, trimmed).
 */
data class MemberCheckState(
    val number: String = "",
    /** The member's name, partly hidden, from the server. */
    val name: String? = null,
    /** The address the code was sent to, partly hidden. */
    val sentTo: String? = null,
    val code: String = "",
    val token: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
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
    /** The district chosen in the village selects; changing it clears the levels below and the pin. */
    val district: AdminAreaDto? = null,
    /** The chosen area for each level, keyed by PROVINCE, DISTRICT, SECTOR, CELL and VILLAGE. */
    val areas: Map<String, AdminAreaDto> = emptyMap(),
)

/** The village levels, from the top down. Each one is chosen from the list of the level above. */
val LEVEL_ORDER: List<String> = listOf("PROVINCE", "DISTRICT", "SECTOR", "CELL", "VILLAGE")

/** One of the village selects, opened on a site. */
data class LevelSelect(val site: Int, val level: String)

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
    /** The member check for the membership number on the About step. */
    val memberCheck: MemberCheckState = MemberCheckState(),
    val sites: List<SiteForm> = listOf(SiteForm()),
    val declaration: Boolean = false,
    val helpers: List<HelperForm> = emptyList(),
    /** True when the person is already signed in: their account details are not asked again. */
    val signedIn: Boolean = false,
    /** The options of each open select, keyed "site/level". */
    val levelOptions: Map<String, List<AdminAreaDto>> = emptyMap(),
    val openSelect: LevelSelect? = null,
    /** The village outline of each site, from its chosen village: rings of (lat, lng). */
    val outlines: Map<Int, List<List<Pair<Double, Double>>>> = emptyMap(),
    /** The site whose map is open, if any. */
    val mapSite: Int? = null,
    val loadingSelect: Boolean = false,
    /** A short message about saving or opening a registration for later. */
    val notice: String? = null,
    /** Problems with the current step. Shown under the form. */
    val problems: List<String> = emptyList(),
    val locateMessage: String? = null,
    val submitted: Boolean = false,
    /** Submit was pressed and the registration is being sent. */
    val sending: Boolean = false,
    /** The server has the registration (not only this phone). */
    val submittedSent: Boolean = false,
    /** Its registration number from the server, e.g. REG-2026-04718. */
    val submittedReference: String? = null,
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
    "OTHER" to t("Other"),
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
