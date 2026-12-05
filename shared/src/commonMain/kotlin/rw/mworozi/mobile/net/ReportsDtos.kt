package rw.mworozi.mobile.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Reports generated from the data (GET /reports), as the web's hooks/use-reports.ts reads them: about a farm, a vet, a
// business, an association or the country, for a period, sent up a level automatically. Every field has a default, so
// a value the server leaves out never stops the list from loading.

@Serializable
data class ReportRowDto(
    val id: String = "",
    /** e.g. RPT-2026-00042 */
    val code: String = "",
    val typeKey: String = "",
    /** e.g. "Farm monthly report · Poultry" */
    val type: String = "",
    /** MONTHLY, QUARTERLY or YEARLY. */
    val frequency: String = "",
    /** e.g. "October 2026" */
    val period: String = "",
    val periodStart: String = "",
    /** Whom it is about: a farm, a vet, an association. */
    val subject: String = "",
    val place: String? = null,
    val valueChain: String? = null,
    /** "RPIA", or "RAB". */
    val sentTo: String? = null,
    /** SENT, RECEIVED or ACKNOWLEDGED. */
    val status: String = "",
    val version: Int = 1,
    val sentAt: String = "",
    val sentAutomatically: Boolean = false,
    val sentFor: String? = null,
)

@Serializable
data class ReportsPageDto(
    val items: List<ReportRowDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val size: Int = 0,
)

@Serializable
data class ReportTypeDto(
    val key: String = "",
    val title: String = "",
    val description: String = "",
    /** FARM, VET, BUSINESS, ASSOCIATION or NATIONAL. */
    val subject: String = "",
    val valueChain: String? = null,
    val frequency: String = "",
    /** ASSOCIATION, NATIONAL or null. */
    val recipient: String? = null,
    val active: Boolean = true,
)

@Serializable
data class ReportFigureDto(
    val key: String = "",
    val label: String = "",
    val value: Double? = null,
    val unit: String? = null,
    val note: String? = null,
    /** Corrected by the sender: what was counted from the data (value is the correction). */
    val counted: Double? = null,
)

@Serializable
data class ReportSectionDto(
    val title: String = "",
    val note: String? = null,
    val head: List<String> = emptyList(),
    /** Each cell is a number or a text. */
    val rows: List<List<JsonElement>> = emptyList(),
)

@Serializable
data class ReportContentDto(
    val figures: List<ReportFigureDto> = emptyList(),
    val sections: List<ReportSectionDto> = emptyList(),
    val notes: List<String> = emptyList(),
)

@Serializable
data class ReportChangeDto(
    val key: String = "",
    val label: String = "",
    val before: Double? = null,
    val after: Double? = null,
)

@Serializable
data class ReportVersionDto(
    val version: Int = 1,
    /** GENERATED, REVISED or CORRECTED. */
    val kind: String = "",
    val at: String = "",
    val reason: String? = null,
    val changes: List<ReportChangeDto> = emptyList(),
    val by: String? = null,
)

@Serializable
data class ReportEventDto(
    /** GENERATED, SENT, REVISED, CORRECTED, VIEWED, ACKNOWLEDGED, SIGNED, DOWNLOADED or SHARED. */
    val kind: String = "",
    val at: String = "",
    /** Who; null when mworozi did it. */
    val by: String? = null,
    val detail: String? = null,
)

@Serializable
data class ReportDetailDto(
    val id: String = "",
    val code: String = "",
    val type: ReportTypeDto = ReportTypeDto(),
    val period: String = "",
    val periodStart: String = "",
    val periodEnd: String = "",
    val subject: String = "",
    val place: String? = null,
    val valueChain: String? = null,
    val sentTo: String? = null,
    val status: String = "",
    val version: Int = 1,
    val sentAt: String = "",
    val sentAutomatically: Boolean = false,
    /** The account it was sent for, as it was then: name, role, phone, email, association, farm… */
    val sentBy: Map<String, String?> = emptyMap(),
    val receivedAt: String? = null,
    val acknowledgedAt: String? = null,
    val acknowledgedBy: String? = null,
    /** The viewer receives it (so may acknowledge it). */
    val recipient: Boolean = false,
    val content: ReportContentDto = ReportContentDto(),
    val versions: List<ReportVersionDto> = emptyList(),
    val events: List<ReportEventDto> = emptyList(),
    val acknowledgedNote: String? = null,
    /** The viewer sent it and its period is open: they can correct its figures. */
    val canCorrect: Boolean = false,
    /** The last day it can change. */
    val closesOn: String = "",
    val signedAt: String? = null,
    val signedBy: String? = null,
    /** The viewer can sign it: their association's (or RAB's) report, not signed yet. */
    val canSign: Boolean = false,
)

@Serializable
internal data class AcknowledgeReportDto(val note: String? = null)

@Serializable
internal data class CorrectReportDto(val figures: Map<String, Double>, val reason: String)

@Serializable
internal data class EmailReportDto(val to: List<String>, val message: String? = null, val format: String)
