package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.NationalAssociationDto
import rw.mworozi.mobile.net.NationalContextDto
import rw.mworozi.mobile.net.NationalKpiDto
import rw.mworozi.mobile.net.NationalSectorDto
import rw.mworozi.mobile.net.nationalAssociations
import rw.mworozi.mobile.net.nationalContext
import rw.mworozi.mobile.net.nationalSector

// The national level's pages (design D1, the web's features/national): the sectors, analytics and the associations
// here; the oversight pages in NationalOversight.kt; registrations and independent farmers in NationalRegistrations.kt.

// ---------- page ids ----------

internal const val NATIONAL_SECTOR = "national-sector"
internal const val NATIONAL_MAP = "national-map"
internal const val NATIONAL_HEALTH = "national-health"
internal const val NATIONAL_SERVICES = "national-services"
internal const val NATIONAL_MOVEMENTS = "national-movements"
internal const val NATIONAL_BUSINESSES = "national-actors"
internal const val NATIONAL_ACTIVITY = "national-activity"
internal const val NATIONAL_ASSOCIATIONS = "national-associations"
internal const val NATIONAL_ANALYTICS = "national-analytics"
internal const val NATIONAL_REGISTRATIONS = "national-registrations"
internal const val NATIONAL_FARMERS = "national-farmers"
internal const val NATIONAL_MEMBER = "national-member"

/** The three sectors, as the web names them when the server's list is not loaded yet. */
private val KnownSectors = listOf("piggery" to "Piggery", "poultry" to "Poultry", "apiculture" to "Beekeeping")

internal fun nationalSectorName(category: String, context: NationalContextDto? = null): String =
    context?.sectors?.firstOrNull { it.category == category }?.name
        ?: KnownSectors.firstOrNull { it.first == category }?.second
        ?: category.replaceFirstChar { it.uppercase() }

/** The pages on the More tab for a national administrator: the sectors, then oversight, then associations and insights. */
internal fun nationalMorePages(me: AuthMeDto): List<AdminPageLink> =
    KnownSectors.map { (category, name) ->
        AdminPageLink("$NATIONAL_SECTOR:$category", name, "The $name sector: actors, production, health and reporting.")
    } + listOf(
        AdminPageLink(NATIONAL_MAP, "National map", "Every approved farm and business with its location, by district."),
        AdminPageLink(NATIONAL_HEALTH, "Animal health", "Health reports across the sectors and where each one stands."),
        AdminPageLink(NATIONAL_SERVICES, "Services & extension", "Vet requests, sectors without a vet, vets, visits and trainings."),
        AdminPageLink(NATIONAL_MOVEMENTS, "Movements & traceability", "Chicks, pigs and honey between actors, and their documents."),
        AdminPageLink(NATIONAL_BUSINESSES, "Regulated businesses", "Hatcheries, feed mills, vets, slaughterhouses, collectors and processors."),
        AdminPageLink(NATIONAL_ASSOCIATIONS, "Associations", "Each association: members, pending registrations and reporting."),
        AdminPageLink(NATIONAL_ANALYTICS, "Analytics", "Every chart of a sector, month by month."),
        AdminPageLink(NATIONAL_ACTIVITY, "Platform activity", "Registrations, records, sign-ins, silent farms and data gaps."),
    )

/** Any national page by its id ("national-sector:poultry", "national-map:district=Gicumbi", …). */
@Composable
internal fun NationalPage(context: AdminContext, me: AuthMeDto, page: String, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    val id = page.substringBefore(':')
    val arg = page.substringAfter(':', "")
    key(page) {
        when (id) {
            NATIONAL_SECTOR -> NationalSectorPage(context, arg, onOpenPage, onBack)
            NATIONAL_ANALYTICS -> NationalAnalyticsPage(context, onBack)
            NATIONAL_ASSOCIATIONS -> NationalAssociationsPage(context, onOpenPage, onBack)
            NATIONAL_REGISTRATIONS -> NationalRegistrationsContent(context, me, arg.ifBlank { null }, onBack)
            NATIONAL_FARMERS -> NationalFarmersContent(context, me, onBack)
            NATIONAL_MEMBER -> MemberReviewScreen(
                api = context.api,
                reference = arg,
                canDecide = false,
                canManageMembers = false,
                onBack = onBack,
                onDecided = {},
                onSessionEnded = context.onSessionEnded,
                decidedElsewhere = true,
            )
            NATIONAL_MAP -> NationalMapPage(context, nationalParams(arg), onOpenPage, onBack)
            NATIONAL_HEALTH -> NationalHealthPage(context, nationalParams(arg)["district"], onOpenPage, onBack)
            NATIONAL_SERVICES -> NationalServicesPage(context, onBack)
            NATIONAL_MOVEMENTS -> NationalMovementsPage(context, arg.ifBlank { null }, onBack)
            NATIONAL_BUSINESSES -> NationalBusinessesPage(context, onOpenPage, onBack)
            NATIONAL_ACTIVITY -> NationalActivityPage(context, onOpenPage, onBack)
            else -> AdminList {
                item { BackButton(onBack) }
                item { MutedText("This page is not available in the app yet.") }
            }
        }
    }
}

/** The person's organisation and the sectors, saved on the phone for every national page. */
@Composable
internal fun rememberNationalContext(context: AdminContext): AdminLoad<NationalContextDto> =
    rememberAdminLoad(context, "national.context", NationalContextDto.serializer()) { context.api.nationalContext() }

// ---------- a sector ----------

@Composable
private fun NationalSectorPage(context: AdminContext, category: String, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    var months by remember { mutableStateOf(6) }
    val names = rememberNationalContext(context).state.value
    val load = rememberAdminLoad(context, "national.sector.$category.$months", NationalSectorDto.serializer()) {
        context.api.nationalSector(category, months)
    }
    val state = load.state
    val s = state.value
    val label = s?.label?.takeIf { it.isNotBlank() } ?: nationalSectorName(category, names)
    AdminList {
        nationalHeader(
            "$label sector",
            "$label sector only · " + (s?.associations?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: "its association") + " and independent farmers",
            onBack,
        )
        item { NationalPeriodChips(months) { months = it } }
        item { SecondaryButton("Movements and traceability") { onOpenPage("$NATIONAL_MOVEMENTS:$category") } }
        item { SecondaryButton("On the map") { onOpenPage(mapPage(category = category)) } }
        nationalLoadState(state)
        if (s != null) {
            if (s.period.isNotBlank()) item { MutedText(s.period + if (s.progress.isNotBlank()) " · ${s.progress}" else "") }
            item { NationalTiles(s.kpis) }
            item {
                AdminCard {
                    Text("Actors by type", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Association members and independent farmers")
                    s.actors.forEach { a ->
                        NationalRow(
                            a.label,
                            "${nationalCount(a.members)} · " + (a.independent?.let { nationalCount(it) } ?: "n/a") +
                                " · ${nationalCount(a.members + (a.independent ?: 0))}",
                        )
                    }
                    val members = s.actors.sumOf { it.members }
                    val independent = s.actors.sumOf { it.independent ?: 0 }
                    NationalRow("Total", "${nationalCount(members)} · ${nationalCount(independent)} · ${nationalCount(members + independent)}")
                    MutedText("Members · independent · total. n/a: this kind of actor registers only through an association.")
                }
            }
            if (s.extra.isNotEmpty()) item { NationalTiles(s.extra) }
            if (s.herd.isNotEmpty()) {
                item { SectionTitle("Herd by category", "Pigs as last recorded by breeding and fattening farms") }
                item { NationalTiles(s.herd) }
            }
            val featured = s.charts.filter { it.featured }
            items(featured) { NationalChartCard(it) }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

// ---------- analytics: every chart of one sector ----------

@Composable
private fun NationalAnalyticsPage(context: AdminContext, onBack: () -> Unit) {
    val names = rememberNationalContext(context).state.value
    val sectors = names?.sectors?.map { it.category to it.name }?.takeIf { it.isNotEmpty() } ?: KnownSectors
    var chosen by remember { mutableStateOf<String?>(null) }
    val category = chosen ?: sectors.first().first
    var months by remember { mutableStateOf(6) }
    val load = rememberAdminLoad(context, "national.sector.$category.$months", NationalSectorDto.serializer()) {
        context.api.nationalSector(category, months)
    }
    val state = load.state
    AdminList {
        nationalHeader("Analytics", "One sector at a time", onBack)
        item { NationalChips(sectors, category) { chosen = it } }
        item { NationalPeriodChips(months) { months = it } }
        nationalLoadState(state)
        state.value?.let { s ->
            if (s.charts.isEmpty()) item { MutedText("No charts for this sector yet.") }
            items(s.charts) { NationalChartCard(it) }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

// ---------- associations ----------

@Composable
private fun NationalAssociationsPage(context: AdminContext, onOpenPage: (String) -> Unit, onBack: () -> Unit) {
    val load = rememberAdminLoad(context, "national.associations", ListSerializer(NationalAssociationDto.serializer())) {
        context.api.nationalAssociations()
    }
    val state = load.state
    var search by remember { mutableStateOf("") }
    var sector by remember { mutableStateOf<String?>(null) }
    AdminList {
        nationalHeader(
            "Associations",
            "After the national level come the associations, one or more per sector. Each association approves and manages its own members; here is how each one is doing.",
            onBack,
        )
        nationalLoadState(state)
        state.value?.let { list ->
            item {
                NationalTiles(
                    listOf(
                        NationalKpiDto("Associations", nationalCount(list.count { it.active }), "${nationalCount(list.sumOf { it.members })} members in total"),
                        NationalKpiDto(
                            "Registrations waiting at associations",
                            nationalCount(list.sumOf { it.pending }),
                            "${list.sumOf { it.farmsPending }} farms added by members waiting too",
                            if (list.any { (it.oldestPendingDays ?: 0) > 7 }) "amber" else null,
                        ),
                        NationalKpiDto(
                            "Without an active administrator",
                            nationalCount(list.count { it.active && it.admins == 0 }),
                            "nobody can approve their members",
                            if (list.any { it.active && it.admins == 0 }) "red" else null,
                        ),
                        NationalKpiDto(
                            "Open health reports",
                            nationalCount(list.sumOf { it.openAlerts }),
                            "on members' farms",
                            if (list.any { it.openAlerts > 0 }) "amber" else null,
                        ),
                    ),
                )
            }
            item { NationalSearch(search, "Code, name or contact") { search = it } }
            item { NationalChips(nationalFilterOptions(list.map { it.sector }, "All sectors"), sector) { sector = it } }
            val shown = list.filter { (sector == null || it.sector == sector) && nationalMatches(search, it.code, it.name, it.shortName, it.contact) }
            item { MutedText("${shown.size} of ${list.size} associations") }
            items(shown) { a -> AssociationCard(a, onOpenPage) }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }
}

@Composable
private fun AssociationCard(a: NationalAssociationDto, onOpenPage: (String) -> Unit) {
    AdminCard {
        NationalCardTitle(a.name, if (a.active) "Active" else "Turned off")
        MutedText(listOf(a.shortName ?: a.code.uppercase(), a.sector).filter { it.isNotBlank() }.joinToString(" · "))
        MutedText(if (a.contact != null) "${a.contact} · ${a.phone.orEmpty()}" else "No administrator yet")
        val change = a.members - a.membersBefore
        NationalRow("Members", "${nationalCount(a.members)} (${if (change >= 0) "+" else ""}$change in 6 months)")
        NationalRow(
            "Pending registrations",
            nationalCount(a.pending) + (a.oldestPendingDays?.let { " · oldest $it days" } ?: if (a.farmsPending == 0) " · none waiting" else ""),
            if ((a.oldestPendingDays ?: 0) > 7) NationalAmber else AdminInk,
        )
        NationalRow("Farms to approve", nationalCount(a.farmsPending))
        NationalRow("Days to decide (median · 90 days)", a.decisionDays?.let { nationalNumber(it) } ?: "—")
        NationalRow("Reporting this month", a.reporting?.let { nationalNumber(it) + "%" } ?: "No farmers")
        NationalRow("Open health reports", nationalCount(a.openAlerts), if (a.openAlerts > 0) NationalAmber else AdminInk)
        NationalRow("Trainings", "${nationalCount(a.trainings)} · ${a.dispatched} vet requests sent")
        NationalRow(
            "Administrators",
            nationalCount(a.admins) + " · " + (a.lastAdminSignIn?.let { "last sign-in ${nationalDate(it)}" } ?: "never signed in"),
            if (a.active && a.admins == 0) NationalRed else AdminInk,
        )
        NationalLinks(
            "Open the ${a.sector.lowercase()} sector" to { onOpenPage("$NATIONAL_SECTOR:${a.category}") },
            "Members on the map" to { onOpenPage(mapPage(category = a.category)) },
        )
    }
}
