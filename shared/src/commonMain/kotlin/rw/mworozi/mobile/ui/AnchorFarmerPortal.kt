package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.data.CachedValue
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.AnchorAreaScopeDto
import rw.mworozi.mobile.net.AnchorFlagDto
import rw.mworozi.mobile.net.AnchorMessageDto
import rw.mworozi.mobile.net.AnchorOverviewDto
import rw.mworozi.mobile.net.AnchorRoleDto
import rw.mworozi.mobile.net.AnchorVisitDto
import rw.mworozi.mobile.net.AreaFarmerDetailDto
import rw.mworozi.mobile.net.AreaFarmerDto
import rw.mworozi.mobile.net.MemberDetailDto
import rw.mworozi.mobile.net.MemberDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewAnchorFlagDto
import rw.mworozi.mobile.net.NewAnchorMessageDto
import rw.mworozi.mobile.net.NewAnchorVisitDto
import rw.mworozi.mobile.net.addAnchorFlag
import rw.mworozi.mobile.net.addAnchorVisit
import rw.mworozi.mobile.net.anchorApplication
import rw.mworozi.mobile.net.anchorApplications
import rw.mworozi.mobile.net.anchorFlags
import rw.mworozi.mobile.net.anchorMessages
import rw.mworozi.mobile.net.anchorOverview
import rw.mworozi.mobile.net.anchorVisitFollowUpDone
import rw.mworozi.mobile.net.anchorVisits
import rw.mworozi.mobile.net.areaFarmer
import rw.mworozi.mobile.net.areaFarmers
import rw.mworozi.mobile.net.reviewAnchorApplication
import rw.mworozi.mobile.net.reviewAnchorFarm
import rw.mworozi.mobile.net.sendAnchorMessage

// An anchor farmer's second view: the area their association gave them, as the web's farmer portal switches to it
// (farmer-portal.tsx's ViewSwitch/anchorView, and hooks/use-anchor.ts for the API shapes). Shared by Android and
// iOS. Every list reads through the same offline cache as the rest of the farmer app; actions (review, visit, flag,
// message) need a connection, same as the web.

private enum class AnchorSection(val label: String) {
    OVERVIEW("Overview"),
    APPLICATIONS("Applications"),
    FARMERS("Farmers"),
    VISITS("Visits"),
    FLAGS("Flags"),
    MESSAGES("Messages"),
}

/**
 * The anchor farmer's area: an overview (the stats the association sees), registrations waiting for review, the
 * area's approved farmers, home visits, concerns raised and messages sent. [role] is the one the person chose, when
 * [rw.mworozi.mobile.net.anchorRoles] returns more than one. [onBack] returns to the person's own farm dashboard.
 */
@Composable
fun AnchorFarmerPortal(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    var section by remember { mutableStateOf(AnchorSection.OVERVIEW) }

    Column(Modifier.fillMaxSize().background(Color(0xFFFAFAFA))) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("← " + t("My farm"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
            }
            Text(t("Anchor farmer"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Navy)
            Text(
                role.associationName.ifBlank { role.association },
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = D3Ink,
            )
            DashMuted(
                listOfNotNull(anchorScopeText(role.scope), if (role.status == "SUSPENDED") t("Suspended") else null)
                    .joinToString(" · "),
            )
        }
        AnchorSectionTabs(section) { section = it }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                AnchorSection.OVERVIEW -> AnchorOverviewSection(api, store, json, role, onSessionEnded) { section = it }
                AnchorSection.APPLICATIONS -> AnchorApplicationsSection(api, store, json, role, onSessionEnded)
                AnchorSection.FARMERS -> AnchorFarmersSection(api, store, json, role, onSessionEnded)
                AnchorSection.VISITS -> AnchorVisitsSection(api, store, json, role, onSessionEnded)
                AnchorSection.FLAGS -> AnchorFlagsSection(api, store, json, role, onSessionEnded)
                AnchorSection.MESSAGES -> AnchorMessagesSection(api, store, json, role, onSessionEnded)
            }
        }
    }
}

@Composable
private fun AnchorSectionTabs(section: AnchorSection, onSelect: (AnchorSection) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnchorSection.entries.forEach { value ->
            val on = value == section
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) D3Navy else D3Tile)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(t(value.label), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else D3Ink)
            }
        }
    }
}

// ---------- overview ----------

@Composable
private fun AnchorOverviewSection(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit,
    onOpenSection: (AnchorSection) -> Unit,
) {
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var overview by remember { mutableStateOf<AnchorOverviewDto?>(null) }

    LaunchedEffect(role.association, refresh) {
        loading = true
        message = null
        val r = loadAnchorCached(
            key = "anchor.overview.${role.association}",
            serializer = AnchorOverviewDto.serializer(),
            store = store,
            json = json,
            onSessionEnded = onSessionEnded,
            onError = { message = it },
        ) { api.anchorOverview() }
        if (r != null) {
            overview = r.value
            fromCache = r.fromCache
            message = r.warning
        }
        loading = false
    }

    val stats = overview?.role?.stats ?: role.stats

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        message?.let { item { DashNote(it) } }
        item {
            DashPanel(t("Your area")) {
                DashTiles(
                    listOf(
                        DashTile(t("Waiting for review"), dashCount(stats.waiting), t("registrations")) { onOpenSection(AnchorSection.APPLICATIONS) },
                        DashTile(t("Forwarded"), dashCount(stats.forwarded), t("sent to the association")) { onOpenSection(AnchorSection.APPLICATIONS) },
                        DashTile(t("Rejected"), dashCount(stats.rejected), t("by you")) { onOpenSection(AnchorSection.APPLICATIONS) },
                        DashTile(t("Visits"), dashCount(stats.visits), t("last 30 days")) { onOpenSection(AnchorSection.VISITS) },
                        DashTile(t("Follow-ups due"), dashCount(stats.followUpsDue), t("visits")) { onOpenSection(AnchorSection.VISITS) },
                        DashTile(t("Open flags"), dashCount(stats.openFlags), t("concerns raised")) { onOpenSection(AnchorSection.FLAGS) },
                        DashTile(t("Messages"), dashCount(stats.messages), t("sent")) { onOpenSection(AnchorSection.MESSAGES) },
                        DashTile(t("Farmers"), dashCount(stats.farmers), t("approved in your area")) { onOpenSection(AnchorSection.FARMERS) },
                    ),
                )
            }
        }
        if (loading && overview == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        }
        overview?.let { o ->
            item {
                DashPanel(t("Registrations waiting"), "${dashCount(o.waiting.size)} " + t("waiting for your review")) {
                    if (o.waiting.isEmpty()) DashMuted(t("Nothing waiting for your review."))
                    o.waiting.take(5).forEach { MemberRow(it) }
                    if (o.waiting.isNotEmpty()) DashLink(t("Review registrations")) { onOpenSection(AnchorSection.APPLICATIONS) }
                }
            }
            if (o.followUps.isNotEmpty()) {
                item {
                    DashPanel(t("Follow-ups due")) {
                        o.followUps.take(5).forEach { VisitRow(it, onMarkDone = null) }
                    }
                }
            }
            item {
                DashPanel(t("Recent visits")) {
                    if (o.recentVisits.isEmpty()) DashMuted(t("No visit logged yet."))
                    o.recentVisits.take(5).forEach { VisitRow(it, onMarkDone = null) }
                }
            }
            item {
                DashPanel(t("Open flags")) {
                    if (o.openFlags.isEmpty()) DashMuted(t("No open concern."))
                    o.openFlags.take(5).forEach { FlagRow(it) }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

// ---------- applications ----------

private enum class AnchorApplicationFilter(val code: String, val label: String) {
    WAITING("WAITING", "Waiting"),
    FORWARDED("FORWARDED", "Forwarded"),
    DECIDED("DECIDED", "Decided"),
    FARMS("FARMS", "Farms waiting"),
}

@Composable
private fun AnchorApplicationsSection(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit,
) {
    var filter by remember { mutableStateOf(AnchorApplicationFilter.WAITING) }
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var applications by remember { mutableStateOf<List<MemberDto>>(emptyList()) }
    var openReference by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(filter, refresh) {
        loading = true
        message = null
        val r = loadAnchorCached(
            key = "anchor.applications.${role.association}.${filter.code}",
            serializer = ListSerializer(MemberDto.serializer()),
            store = store,
            json = json,
            onSessionEnded = onSessionEnded,
            onError = { message = it },
        ) { api.anchorApplications(status = filter.code) }
        if (r != null) {
            applications = r.value
            fromCache = r.fromCache
            message = r.warning
        }
        loading = false
    }

    val open = openReference
    if (open != null) {
        AnchorApplicationDetail(
            api = api,
            reference = open,
            onSessionEnded = onSessionEnded,
            onBack = { openReference = null },
            onChanged = { refresh++ },
        )
        return
    }

    val needle = query.trim().lowercase()
    val shown = applications.filter { m ->
        needle.isEmpty() || listOf(m.firstName, m.lastName, m.reference).joinToString(" ").lowercase().contains(needle)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnchorApplicationFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(t(f.label)) })
                }
            }
        }
        item { DashSearch(query, t("Search by name or reference")) { query = it } }
        message?.let { item { DashNote(it) } }
        if (loading && applications.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else if (shown.isEmpty()) {
            item { DashMuted(t("Nothing here.")) }
        }
        shown.forEach { m ->
            item {
                AnchorListRow(
                    title = "${m.firstName} ${m.lastName}".trim(),
                    lines = listOf(
                        listOfNotNull(m.role?.title, m.district).joinToString(" · "),
                        listOfNotNull(m.phone, "${dashCount(m.sites)} " + t("farms")).joinToString(" · "),
                    ),
                    badge = wordCase(m.status),
                    onClick = { openReference = m.reference },
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

@Composable
private fun AnchorApplicationDetail(
    api: MworoziHttpApi,
    reference: String,
    onSessionEnded: () -> Unit,
    onBack: () -> Unit,
    onChanged: () -> Unit,
) {
    var loading by remember(reference) { mutableStateOf(true) }
    var message by remember(reference) { mutableStateOf<String?>(null) }
    var detail by remember(reference) { mutableStateOf<MemberDetailDto?>(null) }
    var note by remember(reference) { mutableStateOf("") }
    var acting by remember(reference) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        val d = runAnchorAction(onSessionEnded, { message = it }) { api.anchorApplication(reference) }
        if (d != null) detail = d
        loading = false
    }
    LaunchedEffect(reference) { load() }

    fun act(forward: Boolean) {
        acting = true
        scope.launch {
            val r = runAnchorAction(onSessionEnded, { message = it }) {
                api.reviewAnchorApplication(reference, forward, note.ifBlank { null })
            }
            if (r != null) {
                message = if (forward) t("Sent to the association.") else t("Rejected.")
                onChanged()
                load()
            }
            acting = false
        }
    }

    fun actFarm(siteId: String, forward: Boolean) {
        acting = true
        scope.launch {
            val r = runAnchorAction(onSessionEnded, { message = it }) {
                api.reviewAnchorFarm(reference, siteId, forward, note.ifBlank { null })
            }
            if (r != null) {
                detail = r
                message = if (forward) t("Farm sent to the association.") else t("Farm rejected.")
                onChanged()
            }
            acting = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("← " + t("Applications"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
            }
        }
        message?.let { item { DashNote(it) } }
        if (loading && detail == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        }
        detail?.let { d ->
            item {
                DashPanel("${d.firstName} ${d.lastName}".trim(), listOfNotNull(d.role?.title, d.district).joinToString(" · ")) {
                    DashMuted(listOfNotNull(d.phone, d.memberId, wordCase(d.status)).joinToString(" · "))
                    d.decisionNote?.takeIf { it.isNotBlank() }?.let { DashMuted(it) }
                }
            }
            val pendingSites = d.siteDetails.filter { it.status == "PENDING" }
            if (d.status == "SUBMITTED") {
                item {
                    DashPanel(t("Review this registration"), t("Send it on to the association, or reject it with a note.")) {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text(t("Note (optional)")) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DashButton(t("Forward"), enabled = !acting) { act(true) }
                            DashButton(t("Reject"), enabled = !acting) { act(false) }
                        }
                    }
                }
            } else if (pendingSites.isNotEmpty()) {
                item {
                    DashPanel(t("Farms waiting for review"), "${dashCount(pendingSites.size)} " + t("waiting")) {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text(t("Note (optional)")) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        pendingSites.forEach { site ->
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(site.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    DashButton(t("Forward"), enabled = !acting) { actFarm(site.id, true) }
                                    DashButton(t("Reject"), enabled = !acting) { actFarm(site.id, false) }
                                }
                            }
                        }
                    }
                }
            } else {
                item { DashMuted(t("Nothing waiting for your review on this registration.")) }
            }
            if (d.siteDetails.isNotEmpty()) {
                item {
                    DashPanel(t("Farms")) {
                        d.siteDetails.forEach { site ->
                            AnchorListRow(
                                title = site.name,
                                lines = listOfNotNull(site.upi),
                                badge = wordCase(site.status),
                                onClick = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------- farmers in the area ----------

@Composable
private fun AnchorFarmersSection(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var farmers by remember { mutableStateOf<List<AreaFarmerDto>>(emptyList()) }
    var openReference by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(role.association, refresh) {
        loading = true
        message = null
        val r = loadAnchorCached(
            key = "anchor.farmers.${role.association}",
            serializer = ListSerializer(AreaFarmerDto.serializer()),
            store = store,
            json = json,
            onSessionEnded = onSessionEnded,
            onError = { message = it },
        ) { api.areaFarmers() }
        if (r != null) {
            farmers = r.value
            fromCache = r.fromCache
            message = r.warning
        }
        loading = false
    }

    val open = openReference
    if (open != null) {
        AnchorFarmerDetail(api, open, onSessionEnded) { openReference = null }
        return
    }

    val needle = query.trim().lowercase()
    val shown = farmers.filter { f ->
        needle.isEmpty() || listOf(f.name, f.phone, f.reference).joinToString(" ").lowercase().contains(needle)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { DashSearch(query, t("Search farmers in your area")) { query = it } }
        message?.let { item { DashNote(it) } }
        if (loading && farmers.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else if (shown.isEmpty()) {
            item { DashMuted(t("No farmer matches yet.")) }
        }
        shown.forEach { f ->
            item {
                AnchorListRow(
                    title = f.name,
                    lines = listOf(
                        listOfNotNull(f.role.takeIf { it.isNotBlank() }, f.district, f.sector).joinToString(" · "),
                        listOfNotNull(
                            "${dashCount(f.farms)} " + t("farms"),
                            f.nextFollowUp?.let { t("follow-up") + " $it" },
                            if (f.openFlags > 0) "${dashCount(f.openFlags)} " + t("open flags") else null,
                        ).joinToString(" · "),
                    ),
                    badge = if (f.operational == "SUSPENDED") t("Suspended") else t("Active"),
                    onClick = { openReference = f.reference },
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

@Composable
private fun AnchorFarmerDetail(
    api: MworoziHttpApi,
    reference: String,
    onSessionEnded: () -> Unit,
    onBack: () -> Unit,
) {
    var loading by remember(reference) { mutableStateOf(true) }
    var message by remember(reference) { mutableStateOf<String?>(null) }
    var detail by remember(reference) { mutableStateOf<AreaFarmerDetailDto?>(null) }

    LaunchedEffect(reference) {
        loading = true
        val d = runAnchorAction(onSessionEnded, { message = it }) { api.areaFarmer(reference) }
        if (d != null) detail = d
        loading = false
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("← " + t("Farmers"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
            }
        }
        message?.let { item { DashNote(it) } }
        if (loading && detail == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        }
        detail?.let { d ->
            item {
                DashPanel(
                    "${d.member.firstName} ${d.member.lastName}".trim(),
                    listOfNotNull(d.member.role?.title, d.member.district).joinToString(" · "),
                ) {
                    DashMuted(listOfNotNull(d.member.phone, d.member.memberId).joinToString(" · "))
                }
            }
            item {
                DashPanel(t("Visits")) {
                    if (d.visits.isEmpty()) DashMuted(t("No visit logged yet."))
                    d.visits.take(10).forEach { VisitRow(it, onMarkDone = null) }
                }
            }
            item {
                DashPanel(t("Flags")) {
                    if (d.flags.isEmpty()) DashMuted(t("No concern raised."))
                    d.flags.take(10).forEach { FlagRow(it) }
                }
            }
        }
    }
}

// ---------- visits ----------

@Composable
private fun AnchorVisitsSection(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit,
) {
    var filterDue by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var visits by remember { mutableStateOf<List<AnchorVisitDto>>(emptyList()) }
    var formOpen by remember { mutableStateOf(false) }
    var farmerReference by remember { mutableStateOf("") }
    var visitedOn by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var advice by remember { mutableStateOf("") }
    var followUpOn by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(filterDue, refresh) {
        loading = true
        message = null
        val filterCode = if (filterDue) "DUE" else "ALL"
        val r = loadAnchorCached(
            key = "anchor.visits.${role.association}.$filterCode",
            serializer = ListSerializer(AnchorVisitDto.serializer()),
            store = store,
            json = json,
            onSessionEnded = onSessionEnded,
            onError = { message = it },
        ) { api.anchorVisits(filterCode) }
        if (r != null) {
            visits = r.value
            fromCache = r.fromCache
            message = r.warning
        }
        loading = false
    }

    fun submit() {
        if (farmerReference.isBlank() || visitedOn.isBlank() || purpose.isBlank() || notes.isBlank()) {
            message = t("Fill in the farmer, date, purpose and notes.")
            return
        }
        saving = true
        scope.launch {
            val r = runAnchorAction(onSessionEnded, { message = it }) {
                api.addAnchorVisit(
                    NewAnchorVisitDto(
                        reference = farmerReference.trim(),
                        visitedOn = visitedOn.trim(),
                        purpose = purpose.trim(),
                        notes = notes.trim(),
                        advice = advice.trim().ifBlank { null },
                        followUpOn = followUpOn.trim().ifBlank { null },
                    ),
                )
            }
            if (r != null) {
                message = t("Visit saved.")
                farmerReference = ""; visitedOn = ""; purpose = ""; notes = ""; advice = ""; followUpOn = ""
                formOpen = false
                refresh++
            }
            saving = false
        }
    }

    fun markDone(id: String) {
        scope.launch {
            val r = runAnchorAction(onSessionEnded, { message = it }) { api.anchorVisitFollowUpDone(id) }
            if (r != null) {
                message = t("Follow-up marked done.")
                refresh++
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !filterDue, onClick = { filterDue = false }, label = { Text(t("All")) })
                FilterChip(selected = filterDue, onClick = { filterDue = true }, label = { Text(t("Follow-ups due")) })
            }
        }
        message?.let { item { DashNote(it) } }
        item {
            DashPanel(t("Log a visit"), t("Farmer reference, purpose, notes and advice.")) {
                if (!formOpen) {
                    DashButton(t("Log a visit"), enabled = true) { formOpen = true }
                } else {
                    OutlinedTextField(
                        value = farmerReference,
                        onValueChange = { farmerReference = it },
                        label = { Text(t("Farmer reference")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = visitedOn,
                        onValueChange = { visitedOn = it },
                        label = { Text(t("Visited on (YYYY-MM-DD)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = purpose,
                        onValueChange = { purpose = it },
                        label = { Text(t("Purpose")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(t("Notes")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = advice,
                        onValueChange = { advice = it },
                        label = { Text(t("Advice (optional)")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = followUpOn,
                        onValueChange = { followUpOn = it },
                        label = { Text(t("Follow-up on (optional, YYYY-MM-DD)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashButton(if (saving) t("Saving…") else t("Save visit"), enabled = !saving) { submit() }
                        DashButton(t("Cancel"), enabled = !saving) { formOpen = false }
                    }
                }
            }
        }
        if (loading && visits.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else if (visits.isEmpty()) {
            item { DashMuted(t("No visit yet.")) }
        }
        visits.forEach { v ->
            item { VisitRow(v, onMarkDone = { v.id.takeIf { it.isNotBlank() }?.let(::markDone) }) }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

// ---------- flags ----------

@Composable
private fun AnchorFlagsSection(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit,
) {
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var flags by remember { mutableStateOf<List<AnchorFlagDto>>(emptyList()) }
    var formOpen by remember { mutableStateOf(false) }
    var farmerReference by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(refresh) {
        loading = true
        message = null
        val r = loadAnchorCached(
            key = "anchor.flags.${role.association}",
            serializer = ListSerializer(AnchorFlagDto.serializer()),
            store = store,
            json = json,
            onSessionEnded = onSessionEnded,
            onError = { message = it },
        ) { api.anchorFlags() }
        if (r != null) {
            flags = r.value
            fromCache = r.fromCache
            message = r.warning
        }
        loading = false
    }

    fun submit() {
        if (farmerReference.isBlank() || reason.isBlank() || details.isBlank()) {
            message = t("Fill in the farmer, reason and details.")
            return
        }
        saving = true
        scope.launch {
            val r = runAnchorAction(onSessionEnded, { message = it }) {
                api.addAnchorFlag(NewAnchorFlagDto(farmerReference.trim(), reason.trim(), details.trim()))
            }
            if (r != null) {
                message = t("Flag raised.")
                farmerReference = ""; reason = ""; details = ""
                formOpen = false
                refresh++
            }
            saving = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        message?.let { item { DashNote(it) } }
        item {
            DashPanel(t("Raise a flag"), t("A concern about a farmer in your area.")) {
                if (!formOpen) {
                    DashButton(t("Raise a flag"), enabled = true) { formOpen = true }
                } else {
                    OutlinedTextField(
                        value = farmerReference,
                        onValueChange = { farmerReference = it },
                        label = { Text(t("Farmer reference")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(t("Reason")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text(t("Details")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashButton(if (saving) t("Saving…") else t("Raise flag"), enabled = !saving) { submit() }
                        DashButton(t("Cancel"), enabled = !saving) { formOpen = false }
                    }
                }
            }
        }
        if (loading && flags.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else if (flags.isEmpty()) {
            item { DashMuted(t("No flag raised yet.")) }
        }
        flags.forEach { f -> item { FlagRow(f) } }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

// ---------- messages ----------

@Composable
private fun AnchorMessagesSection(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    role: AnchorRoleDto,
    onSessionEnded: () -> Unit,
) {
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var fromCache by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messages by remember { mutableStateOf<List<AnchorMessageDto>>(emptyList()) }
    var formOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var references by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(refresh) {
        loading = true
        message = null
        val r = loadAnchorCached(
            key = "anchor.messages.${role.association}",
            serializer = ListSerializer(AnchorMessageDto.serializer()),
            store = store,
            json = json,
            onSessionEnded = onSessionEnded,
            onError = { message = it },
        ) { api.anchorMessages() }
        if (r != null) {
            messages = r.value
            fromCache = r.fromCache
            message = r.warning
        }
        loading = false
    }

    fun submit() {
        if (title.isBlank() || body.isBlank()) {
            message = t("Write a title and a message.")
            return
        }
        saving = true
        scope.launch {
            val refs = references.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val r = runAnchorAction(onSessionEnded, { message = it }) {
                api.sendAnchorMessage(NewAnchorMessageDto(title.trim(), body.trim(), refs.ifEmpty { null }))
            }
            if (r != null) {
                message = t("Message sent.")
                title = ""; body = ""; references = ""
                formOpen = false
                refresh++
            }
            saving = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        message?.let { item { DashNote(it) } }
        item {
            DashPanel(t("Send a message"), t("To every farmer in your area, or only those you list below.")) {
                if (!formOpen) {
                    DashButton(t("Send a message"), enabled = true) { formOpen = true }
                } else {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(t("Title")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text(t("Message")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = references,
                        onValueChange = { references = it },
                        label = { Text(t("Only these farmer references (optional, comma-separated)")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashButton(if (saving) t("Sending…") else t("Send"), enabled = !saving) { submit() }
                        DashButton(t("Cancel"), enabled = !saving) { formOpen = false }
                    }
                }
            }
        }
        if (loading && messages.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else if (messages.isEmpty()) {
            item { DashMuted(t("No message sent yet.")) }
        }
        messages.forEach { m -> item { MessageRow(m) } }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading) { refresh++ }
                if (fromCache) DashMuted(t("Saved on this phone. It updates when the phone is online."))
            }
        }
    }
}

// ---------- rows ----------

@Composable
private fun AnchorListRow(title: String, lines: List<String>, badge: String?, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title.ifBlank { t("Unnamed") }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
            badge?.takeIf { it.isNotBlank() }?.let { DashBadge(it, DashTone.PLAIN) }
        }
        lines.filter { it.isNotBlank() }.forEach { DashMuted(it) }
    }
}

@Composable
private fun MemberRow(m: MemberDto) {
    AnchorListRow(
        title = "${m.firstName} ${m.lastName}".trim(),
        lines = listOf(
            listOfNotNull(m.role?.title, m.district).joinToString(" · "),
            listOfNotNull(m.phone, wordCase(m.status)).joinToString(" · "),
        ),
        badge = null,
        onClick = null,
    )
}

@Composable
private fun VisitRow(v: AnchorVisitDto, onMarkDone: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                v.farmer?.takeIf { it.isNotBlank() } ?: v.reference.orEmpty(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = D3Ink,
                modifier = Modifier.weight(1f),
            )
            if (v.followUpOn != null) {
                DashBadge(
                    if (v.followUpDone) t("Follow-up done") else t("Follow-up due"),
                    if (v.followUpDone) DashTone.OK else DashTone.WARN,
                )
            }
        }
        DashMuted(listOfNotNull(v.purpose, v.visitedOn).joinToString(" · "))
        v.notes?.takeIf { it.isNotBlank() }?.let { DashMuted(it) }
        v.advice?.takeIf { it.isNotBlank() }?.let { DashMuted(t("Advice") + ": $it") }
        v.followUpOn?.let { DashMuted(t("Follow-up") + ": $it") }
        if (onMarkDone != null && v.followUpOn != null && !v.followUpDone) {
            DashLink(t("Mark follow-up done"), onMarkDone)
        }
    }
}

@Composable
private fun FlagRow(f: AnchorFlagDto) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                f.farmer?.takeIf { it.isNotBlank() } ?: f.reference.orEmpty(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = D3Ink,
                modifier = Modifier.weight(1f),
            )
            DashBadge(if (f.status == "RESOLVED") t("Resolved") else t("Open"), if (f.status == "RESOLVED") DashTone.OK else DashTone.WARN)
        }
        DashMuted(f.reason)
        f.details?.takeIf { it.isNotBlank() }?.let { DashMuted(it) }
        f.resolution?.takeIf { it.isNotBlank() }?.let { DashMuted(t("Resolution") + ": $it") }
    }
}

@Composable
private fun MessageRow(m: AnchorMessageDto) {
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(m.title.ifBlank { t("Message") }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
        DashMuted(m.body)
        DashMuted(listOfNotNull("${dashCount(m.recipients)} " + t("recipients"), m.audience, m.createdAt).joinToString(" · "))
    }
}

// ---------- helpers ----------

/** Network-first, with the usual offline fallback and session/notice handling for the farmer app's style. */
private suspend fun <T> loadAnchorCached(
    key: String,
    serializer: KSerializer<T>,
    store: KeyValueStore,
    json: Json,
    onSessionEnded: () -> Unit,
    onError: (String) -> Unit,
    fetch: suspend () -> T,
): CachedValue<T>? = try {
    cached(key, serializer, store, json, fetch)
} catch (e: ResponseException) {
    when (e.response.status.value) {
        401 -> onSessionEnded()
        403 -> onError(t("You cannot view this in your anchor area."))
        404 -> onError(t("Not found. It may have been removed."))
        else -> onError(t("The server is not available. Try again later."))
    }
    null
} catch (e: IOException) {
    onError(t("No connection, and nothing is saved on this phone yet. Connect once to load it."))
    null
} catch (e: SerializationException) {
    onError(t("The server sent an answer the app does not understand."))
    null
}

/** A one-off call (a detail read, or an action) with the same error handling, without caching. */
private suspend fun <T> runAnchorAction(
    onSessionEnded: () -> Unit,
    onError: (String) -> Unit,
    block: suspend () -> T,
): T? = try {
    block()
} catch (e: ResponseException) {
    when (e.response.status.value) {
        401 -> onSessionEnded()
        400, 409 -> onError(t("That could not be saved. Check the details and try again."))
        403 -> onError(t("You cannot do this in your anchor area."))
        404 -> onError(t("Not found. It may have been removed."))
        else -> onError(t("The server is not available. Try again later."))
    }
    null
} catch (e: IOException) {
    onError(t("No connection. Try again once the phone is online."))
    null
} catch (e: SerializationException) {
    onError(t("The server sent an answer the app does not understand."))
    null
}

/** "SUBMITTED" → "Submitted", "HIGH_MOISTURE" → "High moisture". */
private fun wordCase(status: String): String =
    status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

private val ANCHOR_LEVEL_WORD: Map<String, Pair<String, String>> = mapOf(
    "PROVINCE" to ("province" to "provinces"),
    "DISTRICT" to ("district" to "districts"),
    "SECTOR" to ("sector" to "sectors"),
    "CELL" to ("cell" to "cells"),
)

/** "Byumba and Rukomo sectors", or "No area yet"; a name already ending with the level's word keeps its own. */
private fun anchorScopeText(scope: AnchorAreaScopeDto): String {
    val level = scope.level
    if (level == null || scope.areas.isEmpty()) return t("No area yet")
    val names = scope.areas.map { it.name }
    val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + " " + t("and") + " " + names.last()
    val word = ANCHOR_LEVEL_WORD[level] ?: (level.lowercase() to level.lowercase())
    return if (names.all { it.lowercase().endsWith(word.first) }) list else "$list ${if (names.size == 1) word.first else word.second}"
}
