package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// The national level (RAB, MINAGRI and the other organisations), as the server's NationalController and
// NationalInsightsService send it. Every field has a default, so a field the server leaves out or sends as null
// never stops a page from loading.

// ---------- shared shapes ----------

/** A number tile: [tone] is blue, red, amber, green or null. */
@Serializable
data class NationalKpiDto(
    val label: String = "",
    val value: String = "",
    val sub: String = "",
    val tone: String? = null,
)

/** One line of a chart: one value per label, null when nothing was reported. */
@Serializable
data class NationalSeriesDto(
    val name: String = "",
    val values: List<Double?> = emptyList(),
)

@Serializable
data class NationalChartDto(
    val key: String = "",
    val title: String = "",
    val meta: String = "",
    val unit: String = "",
    val labels: List<String> = emptyList(),
    val series: List<NationalSeriesDto> = emptyList(),
    val note: String? = null,
    /** What the labels are: Month, Stage, Breed or Sector. */
    val by: String = "Month",
    /** Shown on the sector page; Analytics shows every chart. */
    val featured: Boolean = true,
)

/** A step in a registration's or a farmer's history. */
@Serializable
data class NationalHistoryDto(
    val on: String = "",
    val by: String = "",
    val event: String = "",
    val detail: String = "",
)

// ---------- context and counts ----------

@Serializable
data class NationalOrganisationDto(
    val code: String = "",
    val name: String = "",
    val shortName: String? = null,
    val description: String? = null,
)

/** One active category (sector). */
@Serializable
data class NationalSectorInfoDto(
    val category: String = "",
    val name: String = "",
    val description: String = "",
    val associations: List<String> = emptyList(),
)

/** GET /national/context: the person's organisation and access, the sectors and the registrations waiting. */
@Serializable
data class NationalContextDto(
    val organisation: NationalOrganisationDto? = null,
    /** ADMIN or VIEWER. */
    val access: String = "ADMIN",
    val sectors: List<NationalSectorInfoDto> = emptyList(),
    val registrations: Int = 0,
)

@Serializable
data class NationalCountsDto(val registrations: Int = 0)

// ---------- the national dashboard ----------

@Serializable
data class NationalSectorCardDto(
    val category: String = "",
    val label: String = "",
    val actors: Int = 0,
    val members: Int = 0,
    val independent: Int = 0,
    val associations: List<String> = emptyList(),
    val pendingAssociation: Int = 0,
    val pendingNational: Int = 0,
    /** % of active farmers who recorded something this month; null without farmers. */
    val reporting: Double? = null,
    val healthReported: Int = 0,
    val healthConfirmed: Int = 0,
    val outputLabel: String = "",
    val output: Double = 0.0,
    val outputUnit: String = "",
)

/** [type] is Reporting, Registration or Health; [link] the web page it opens. */
@Serializable
data class NationalAlertDto(
    val on: String = "",
    val title: String = "",
    val sub: String = "",
    val type: String = "",
    val link: String = "",
)

/** A registration of a farmer not under an association (or one forwarded to an association). */
@Serializable
data class NationalApplicantDto(
    val reference: String = "",
    val name: String = "",
    val phone: String = "",
    val category: String = "",
    val sector: String = "",
    val role: String = "",
    val farm: String = "",
    val province: String? = null,
    val district: String? = null,
    /** Not under an association, Declares membership · …, or Forwarded to …. */
    val association: String = "",
    /** The association name the applicant typed, when they declare one. */
    val declared: String? = null,
    val submitted: String = "",
    val decided: String? = null,
    /** Pending review, More information requested, Forwarded to association, Approved or Rejected. */
    val status: String = "",
    val note: String? = null,
    val history: List<NationalHistoryDto> = emptyList(),
    val photo: String? = null,
)

@Serializable
data class NationalDashboardDto(
    val period: String = "",
    val months: Int = 6,
    val progress: String = "",
    val sectors: List<NationalSectorCardDto> = emptyList(),
    val alerts: List<NationalAlertDto> = emptyList(),
    val toApprove: List<NationalApplicantDto> = emptyList(),
    val charts: List<NationalChartDto> = emptyList(),
    val reporting: NationalChartDto? = null,
)

@Serializable
data class NationalPulseItemDto(
    val label: String = "",
    val value: Int = 0,
    val previous: Int = 0,
    val link: String = "",
)

@Serializable
data class NationalTopDistrictDto(
    val district: String = "",
    val province: String? = null,
    val farms: Int = 0,
    val recording: Int = 0,
    val openAlerts: Int = 0,
)

/** GET /national/pulse: this week against the week before, and the busiest districts. */
@Serializable
data class NationalPulseDto(
    val thisWeek: List<NationalPulseItemDto> = emptyList(),
    val districts: List<NationalTopDistrictDto> = emptyList(),
)

// ---------- a sector ----------

/** [independent] is null when this kind of actor registers only through an association. */
@Serializable
data class NationalActorTypeDto(
    val label: String = "",
    val members: Int = 0,
    val independent: Int? = null,
)

@Serializable
data class NationalSectorDto(
    val category: String = "",
    val label: String = "",
    val period: String = "",
    val months: Int = 6,
    val progress: String = "",
    val associations: List<String> = emptyList(),
    val kpis: List<NationalKpiDto> = emptyList(),
    val actors: List<NationalActorTypeDto> = emptyList(),
    val extra: List<NationalKpiDto> = emptyList(),
    /** Piggery: pigs by category, as last recorded. */
    val herd: List<NationalKpiDto> = emptyList(),
    val charts: List<NationalChartDto> = emptyList(),
)

// ---------- associations ----------

@Serializable
data class NationalAssociationDto(
    val code: String = "",
    val name: String = "",
    val shortName: String? = null,
    val category: String = "",
    val sector: String = "",
    val contact: String? = null,
    val phone: String? = null,
    val members: Int = 0,
    val pending: Int = 0,
    val reporting: Double? = null,
    val active: Boolean = true,
    /** Members six months ago. */
    val membersBefore: Int = 0,
    val farmsPending: Int = 0,
    val oldestPendingDays: Int? = null,
    /** Median days from submission to decision, last 90 days. */
    val decisionDays: Double? = null,
    val admins: Int = 0,
    val lastAdminSignIn: String? = null,
    /** Trainings held in the last 6 months. */
    val trainings: Int = 0,
    /** Vet requests sent to vets in the last 6 months. */
    val dispatched: Int = 0,
    val openAlerts: Int = 0,
)

// ---------- registrations and independent farmers ----------

@Serializable
data class NationalAssociationOptionDto(
    val code: String = "",
    val name: String = "",
    val category: String = "",
)

@Serializable
data class NationalRegistrationsDto(
    val kpis: List<NationalKpiDto> = emptyList(),
    val rows: List<NationalApplicantDto> = emptyList(),
    val associations: List<NationalAssociationOptionDto> = emptyList(),
)

@Serializable
data class NationalFarmerDto(
    val reference: String = "",
    val record: String = "",
    val name: String = "",
    val phone: String = "",
    val category: String = "",
    val sector: String = "",
    val role: String = "",
    val province: String? = null,
    val district: String? = null,
    val approved: String? = null,
    val lastRecord: String? = null,
    /** Active or Suspended. */
    val status: String = "",
    val history: List<NationalHistoryDto> = emptyList(),
    val photo: String? = null,
)

@Serializable
data class NationalFarmersDto(
    val kpis: List<NationalKpiDto> = emptyList(),
    val rows: List<NationalFarmerDto> = emptyList(),
)

/** POST approve / reactivate: an optional note. */
@Serializable
data class NationalNoteDto(val note: String? = null)

/** POST reject / suspend: the reason the person is told. */
@Serializable
data class NationalReasonDto(val reason: String = "")

/** POST request-info: what the applicant should send. */
@Serializable
data class NationalMessageDto(val message: String = "")

/** POST forward: the association's code, and an optional note to it. */
@Serializable
data class NationalForwardDto(val association: String = "", val note: String? = null)

// ---------- the national map ----------

@Serializable
data class NationalMapPointDto(
    val siteId: String = "",
    val code: String = "",
    val name: String = "",
    val owner: String = "",
    val role: String = "",
    val roleTitle: String = "",
    val category: String = "",
    val sector: String = "",
    val production: String? = null,
    val district: String? = null,
    val province: String? = null,
    /** The administrative sector. */
    val area: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    /** Active, Pending activation or Suspended. */
    val status: String = "",
    val lastRecord: String? = null,
)

@Serializable
data class NationalMapDistrictDto(
    val district: String = "",
    val province: String? = null,
    val farms: Int = 0,
    val independent: Int = 0,
    val businesses: Int = 0,
    val vets: Int = 0,
    /** Farms with a record this month. */
    val recording: Int = 0,
    val openAlerts: Int = 0,
    /** The district outline, as GeoJSON geometry. */
    val geometry: JsonElement? = null,
)

@Serializable
data class NationalRoleOptionDto(
    val role: String = "",
    val title: String = "",
    val category: String = "",
)

@Serializable
data class NationalMapDto(
    val points: List<NationalMapPointDto> = emptyList(),
    val districts: List<NationalMapDistrictDto> = emptyList(),
    val roles: List<NationalRoleOptionDto> = emptyList(),
)

// ---------- animal health ----------

@Serializable
data class NationalHealthEventDto(
    val reference: String = "",
    val on: String = "",
    val category: String = "",
    val sector: String = "",
    val kind: String = "",
    val detail: String = "",
    val farm: String = "",
    val owner: String = "",
    val district: String? = null,
    val status: String = "",
    val open: Boolean = false,
    val confirmed: Boolean = false,
    val affected: Int? = null,
    val deaths: Int? = null,
    val vetInformed: Boolean = false,
    val daysOpen: Int = 0,
)

@Serializable
data class NationalHealthDistrictDto(
    val district: String = "",
    val province: String? = null,
    val reports: Int = 0,
    val open: Int = 0,
    val confirmed: Int = 0,
    val affected: Int = 0,
    val deaths: Int = 0,
    val farms: Int = 0,
    val vaccinated: Int = 0,
)

@Serializable
data class NationalHealthDto(
    val period: String = "",
    val kpis: List<NationalKpiDto> = emptyList(),
    val charts: List<NationalChartDto> = emptyList(),
    val districts: List<NationalHealthDistrictDto> = emptyList(),
    val open: List<NationalHealthEventDto> = emptyList(),
    val recent: List<NationalHealthEventDto> = emptyList(),
)

// ---------- services and extension ----------

@Serializable
data class NationalCoverageGapDto(
    val category: String = "",
    val sector: String = "",
    val district: String? = null,
    val area: String = "",
    val farms: Int = 0,
)

@Serializable
data class NationalVetDto(
    val siteId: String = "",
    val code: String = "",
    val name: String = "",
    val owner: String = "",
    val phone: String = "",
    val category: String = "",
    val sector: String = "",
    val district: String? = null,
    val areas: Int = 0,
    /** Available, Busy or Away. */
    val availability: String = "",
    val until: String? = null,
    val note: String? = null,
    val openVisits: Int = 0,
    val completed: Int = 0,
)

@Serializable
data class NationalServiceRequestDto(
    val code: String = "",
    val on: String = "",
    val category: String = "",
    val sector: String = "",
    val farm: String = "",
    val owner: String = "",
    val district: String? = null,
    val area: String? = null,
    val service: String = "",
    val reason: String = "",
    val status: String = "",
    val provider: String? = null,
    val hoursToAccept: Int? = null,
    val daysOpen: Int = 0,
    val uncovered: Boolean = false,
)

@Serializable
data class NationalTrainingDto(
    val code: String = "",
    val on: String = "",
    val kind: String = "",
    val title: String = "",
    val sector: String = "",
    val organiser: String = "",
    val district: String? = null,
    val registered: Int = 0,
    val attended: Int? = null,
    val status: String = "",
)

@Serializable
data class NationalServicesDto(
    val period: String = "",
    val kpis: List<NationalKpiDto> = emptyList(),
    val charts: List<NationalChartDto> = emptyList(),
    val gaps: List<NationalCoverageGapDto> = emptyList(),
    val vets: List<NationalVetDto> = emptyList(),
    val requests: List<NationalServiceRequestDto> = emptyList(),
    val trainings: List<NationalTrainingDto> = emptyList(),
)

// ---------- movements and traceability ----------

/** A table of mixed cells: text, numbers, dates ("2026-10-21") or null. */
@Serializable
data class NationalTableDto(
    val key: String = "",
    val title: String = "",
    val sub: String = "",
    val head: List<String> = emptyList(),
    val rows: List<List<JsonElement>> = emptyList(),
)

@Serializable
data class NationalMovementsDto(
    val category: String = "",
    val sector: String = "",
    val period: String = "",
    val kpis: List<NationalKpiDto> = emptyList(),
    val charts: List<NationalChartDto> = emptyList(),
    val tables: List<NationalTableDto> = emptyList(),
)

// ---------- regulated businesses ----------

@Serializable
data class NationalBusinessDto(
    val siteId: String = "",
    val code: String = "",
    val name: String = "",
    val owner: String = "",
    val phone: String = "",
    val role: String = "",
    val roleTitle: String = "",
    val category: String = "",
    val sector: String = "",
    val association: String = "",
    val district: String? = null,
    val province: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val approved: String? = null,
    val lastActivity: String? = null,
    val volume: String = "",
    val issues: Int = 0,
    val status: String = "",
)

@Serializable
data class NationalBusinessesDto(
    val period: String = "",
    val kpis: List<NationalKpiDto> = emptyList(),
    val roles: List<NationalRoleOptionDto> = emptyList(),
    val rows: List<NationalBusinessDto> = emptyList(),
)

// ---------- platform activity ----------

@Serializable
data class NationalSilentDistrictDto(
    val district: String = "",
    val province: String? = null,
    val farms: Int = 0,
    val days30: Int = 0,
    val days60: Int = 0,
    val days90: Int = 0,
)

@Serializable
data class NationalSilentFarmDto(
    val code: String = "",
    val farm: String = "",
    val owner: String = "",
    val category: String = "",
    val sector: String = "",
    val district: String? = null,
    val association: String = "",
    val lastRecord: String? = null,
    /** Null: no record since approval. */
    val days: Int? = null,
)

@Serializable
data class NationalDataGapDto(
    val kind: String = "",
    val count: Int = 0,
    val detail: String = "",
    val link: String = "",
)

@Serializable
data class NationalActivityDto(
    val period: String = "",
    val kpis: List<NationalKpiDto> = emptyList(),
    val charts: List<NationalChartDto> = emptyList(),
    val silent: List<NationalSilentDistrictDto> = emptyList(),
    val silentFarms: List<NationalSilentFarmDto> = emptyList(),
    val gaps: List<NationalDataGapDto> = emptyList(),
)
