package rw.mworozi.mobile.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import rw.mworozi.mobile.data.AdminRepository
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.AdministratorDto
import rw.mworozi.mobile.net.DashboardDto
import rw.mworozi.mobile.net.FarmRecordsDto
import rw.mworozi.mobile.net.InvitationDto
import rw.mworozi.mobile.net.MemberRecordsDto
import java.io.IOException

// ---------- a screen that loads one thing from the server, or from the copy on this phone ----------

data class AdminLoadState<T>(
    val loading: Boolean = true,
    val value: T? = null,
    val fromCache: Boolean = false,
    val message: String? = null,
    val needsSignIn: Boolean = false,
    /** The role may not see this (for example administrators, for an association administrator). */
    val notAllowed: Boolean = false,
)

class AdminLoadViewModel<T>(
    private val container: AppContainer,
    private val load: suspend (AdminRepository) -> AdminRepository.Loaded<T>,
) : ViewModel() {

    private val _state = MutableStateFlow(AdminLoadState<T>())
    val state: StateFlow<AdminLoadState<T>> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (!container.auth.isSignedIn) {
                _state.update { it.copy(loading = false, needsSignIn = true) }
                return@launch
            }
            _state.update { it.copy(loading = true, message = null) }
            try {
                val loaded = load(container.admin)
                _state.update { it.copy(loading = false, value = loaded.value, fromCache = loaded.fromCache) }
            } catch (e: IOException) {
                // Offline: the copy saved here is shown. Only a screen with nothing saved yet says so.
                _state.update {
                    it.copy(
                        loading = false,
                        message = if (it.value == null) t("No connection, and nothing is saved on this phone yet. Connect once to load it.") else null,
                    )
                }
            } catch (e: HttpException) {
                when (e.code()) {
                    401 -> _state.update { it.copy(loading = false, needsSignIn = true) }
                    403 -> _state.update { it.copy(loading = false, notAllowed = true) }
                    404 -> _state.update { it.copy(loading = false, message = t("This is not in your area, or no longer exists.")) }
                    else -> _state.update { it.copy(loading = false, message = t("The server is not available. Try again later.")) }
                }
            } catch (e: SerializationException) {
                _state.update { it.copy(loading = false, message = t("The server sent an answer the app does not understand.")) }
            }
        }
    }

    companion object {
        fun <T> factory(container: AppContainer, load: suspend (AdminRepository) -> AdminRepository.Loaded<T>) =
            viewModelFactory {
                initializer { AdminLoadViewModel(container, load) }
            }
    }
}

// ---------- the admin area: four tabs at the bottom, like the web's sections ----------

private const val TAB_DASHBOARD = 0
private const val TAB_REVIEW = 1
private const val TAB_MEMBERS = 2
private const val TAB_MORE = 3

/** The administrator's home: a bottom bar with the sections a phone can show. */
@Composable
fun AdminHome(
    container: AppContainer,
    onOpenMember: (String) -> Unit,
    onNeedsSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_DASHBOARD) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == TAB_DASHBOARD,
                    onClick = { tab = TAB_DASHBOARD },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text(t("Dashboard")) },
                )
                NavigationBarItem(
                    selected = tab == TAB_REVIEW,
                    onClick = { tab = TAB_REVIEW },
                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                    label = { Text(t("Review")) },
                )
                NavigationBarItem(
                    selected = tab == TAB_MEMBERS,
                    onClick = { tab = TAB_MEMBERS },
                    icon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    label = { Text(t("Members")) },
                )
                NavigationBarItem(
                    selected = tab == TAB_MORE,
                    onClick = { tab = TAB_MORE },
                    icon = { Icon(Icons.Filled.Menu, contentDescription = null) },
                    label = { Text(t("More")) },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                TAB_DASHBOARD -> DashboardTab(container, onNeedsSignIn)
                TAB_REVIEW -> ListTab(container, AdminListState.FILTER_TO_REVIEW, t("Review registrations"), onOpenMember, onNeedsSignIn)
                TAB_MEMBERS -> ListTab(container, AdminListState.FILTER_ALL, t("Members"), onOpenMember, onNeedsSignIn)
                else -> MoreTab(container, onNeedsSignIn, onSignOut)
            }
        }
    }
}

@Composable
private fun ListTab(
    container: AppContainer,
    filter: String,
    title: String,
    onOpenMember: (String) -> Unit,
    onNeedsSignIn: () -> Unit,
) {
    val viewModel: AdminListViewModel = viewModel(key = "admin-list-$filter", factory = AdminListViewModel.factory(container, filter))
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.needsSignIn) {
        if (state.needsSignIn) onNeedsSignIn()
    }
    AdminListScreen(viewModel = viewModel, onOpen = onOpenMember, title = title)
}

@Composable
private fun DashboardTab(container: AppContainer, onNeedsSignIn: () -> Unit) {
    // An association administrator's home is their association's dashboard (design D3), as on the web. The saved
    // copy is kept under the association's name, so another administrator on this phone never sees it offline.
    if (container.auth.adminRole == "ASSOCIATION_ADMIN") {
        AssociationOverviewScreen(
            container = container,
            scope = "own:" + (container.auth.adminScope ?: container.auth.adminName.orEmpty()),
            onNeedsSignIn = onNeedsSignIn,
            onBack = null,
        )
        return
    }
    // A system administrator: the web's platform dashboard (shared with the iPhone app), and every association to
    // open, read-only.
    if (container.auth.adminRole == "SYSTEM_ADMIN") {
        var opened by rememberSaveable { mutableStateOf<String?>(null) }
        opened?.let { code ->
            AssociationOverviewScreen(container, scope = "view:$code", onNeedsSignIn = onNeedsSignIn, onBack = { opened = null })
            return
        }
        val platform: AdminLoadViewModel<rw.mworozi.mobile.net.PlatformOverviewDto> = viewModel(
            key = "admin-platform",
            factory = AdminLoadViewModel.factory(container) { it.loadPlatform() },
        )
        val rows: AdminLoadViewModel<List<rw.mworozi.mobile.net.AdminAssociationRowDto>> = viewModel(
            key = "admin-associations",
            factory = AdminLoadViewModel.factory(container) { it.loadAdminAssociations() },
        )
        val ps by platform.state.collectAsStateWithLifecycle()
        val rs by rows.state.collectAsStateWithLifecycle()
        LaunchedEffect(ps.needsSignIn) { if (ps.needsSignIn) onNeedsSignIn() }
        rw.mworozi.mobile.ui.PlatformDashboardScreen(
            overview = ps.value,
            associations = rs.value,
            loading = ps.loading || rs.loading,
            fromCache = ps.fromCache,
            message = ps.message,
            onRefresh = {
                platform.refresh()
                rows.refresh()
            },
            onOpenAssociation = { opened = it },
        )
        return
    }
    val viewModel: AdminLoadViewModel<DashboardDto> = viewModel(
        key = "admin-dashboard",
        factory = AdminLoadViewModel.factory(container) { it.loadDashboard() },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.needsSignIn) {
        if (state.needsSignIn) onNeedsSignIn()
    }
    // An association opened from the list below: its own dashboard replaces this one until Back.
    var openedRole by rememberSaveable { mutableStateOf<String?>(null) }
    openedRole?.let { roleId ->
        AssociationOverviewScreen(
            container = container,
            scope = roleId,
            onNeedsSignIn = onNeedsSignIn,
            onBack = {
                openedRole = null
                viewModel.refresh()
            },
        )
        return
    }
    val d = state.value
    // Laid out like the demo's administrative dashboard (AdminDashboard-adm): a header, then one card per section.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Administrative dashboard"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(t("Administration"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (d != null) {
                    val scope = if (d.scope == "PLATFORM") t("Whole platform") else d.association?.name ?: t("Your association")
                    val status = if (state.fromCache) t("Saved on this phone. It updates when the phone is online.") else t("Up to date")
                    Text("$scope · $status", style = MaterialTheme.typography.bodySmall, color = DashMuted)
                }
            }
        }
        if (d != null) {
            item {
                DashCard(t("Users by role")) {
                    DashTableRow(t("Role"), t("Users"), header = true)
                    DashTableRow(t("System administrator"), d.users.systemAdmins.toString())
                    DashTableRow(t("Association administrator"), d.users.associationAdmins.toString())
                    DashTableRow(t("Farmers and businesses"), d.users.farmers.toString())
                }
            }
            item {
                DashCard(t("Registrations")) {
                    TileGrid(
                        listOf(
                            t("Waiting for review") to d.registrations.submitted,
                            t("Approved") to d.registrations.approved,
                            t("Rejected") to d.registrations.rejected,
                        ),
                    )
                }
            }
            item {
                DashCard(t("Invitations")) {
                    TileGrid(
                        listOf(
                            t("Waiting for a password") to d.invitations.pending,
                            t("Active") to d.invitations.active,
                            t("Need a new link") to d.invitations.expired,
                            t("Revoked") to d.invitations.revoked,
                        ),
                    )
                }
            }
            d.associations?.let { a ->
                item { DashCard(t("Associations")) { TileGrid(listOf(t("Active") to a.active, t("All") to a.total)) } }
            }
            item { AssociationRolesSection(container) { roleId -> openedRole = roleId } }
            item {
                DashCard(t("Security, last 24 hours")) {
                    d.security?.let { sec -> TileGrid(listOf(t("Sign-ins") to sec.signIns, t("Failed sign-ins") to sec.wrongPasswords)) }
                    if (d.security == null) NotConnected(t("Sign-ins are shown for the whole platform, to system administrators."))
                    NotConnected(t("Accounts locked after wrong codes are not counted yet."))
                }
            }
            // The demo's remaining sections. The server does not report these yet, so each says so, rather than showing a number.
            item { DashCard(t("Integrations (RESTful APIs)")) { NotConnected(t("No external system is connected to the server yet.")) } }
            item { DashCard(t("Hosting, backup and disaster recovery")) { NotConnected(t("Backup and restore status is not reported by the server yet.")) } }
            item { DashCard(t("Field devices and notifications")) { NotConnected(t("Device sync, SMS and email counts are not reported yet. SMS is not connected.")) } }
            item { DashCard(t("Open incidents and defects by priority")) { NotConnected(t("Incidents and defects are not recorded in the server yet.")) } }
        }
        state.message?.let { message ->
            item { Text(message, style = MaterialTheme.typography.bodyMedium) }
        }
        if (state.loading && d == null) item { CircularProgressIndicator() }
        item {
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }
    }
}

private val DashMuted = Color(0xFF71717A)
private val DashLine = Color(0xFFE4E4E7)

/** One section of the dashboard, as the demo draws them: a white card with a light border and a title. */
@Composable
private fun DashCard(title: String?, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, DashLine, RoundedCornerShape(12.dp))
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        title?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        content()
    }
}

/** A row of the demo's "Users by role" table. */
@Composable
private fun DashTableRow(label: String, value: String, header: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium, color = if (header) DashMuted else Color.Unspecified)
        Text(value, style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall, color = if (header) DashMuted else Color.Unspecified)
    }
    if (header) HorizontalDivider(color = DashLine)
}

/** A dashboard section whose figures the server does not report yet: it says so, instead of showing a number. */
@Composable
private fun NotConnected(text: String) {
    SectionCard {
        Text(t("Not connected yet"), style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MoreTab(container: AppContainer, onNeedsSignIn: () -> Unit, onSignOut: () -> Unit) {
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    val role = container.auth.adminRole
    when (section) {
        "invitations" -> {
            val viewModel: AdminLoadViewModel<List<InvitationDto>> = viewModel(
                key = "admin-invitations",
                factory = AdminLoadViewModel.factory(container) { it.loadInvitations() },
            )
            LoadedListScreen(viewModel, onNeedsSignIn, title = t("Invitations"), onBack = { section = null }) { list ->
                items(list, key = { it.id }) { invitation -> InvitationCard(invitation) }
            }
        }
        "administrators" -> {
            val viewModel: AdminLoadViewModel<List<AdministratorDto>> = viewModel(
                key = "admin-administrators",
                factory = AdminLoadViewModel.factory(container) { it.loadAdministrators() },
            )
            LoadedListScreen(viewModel, onNeedsSignIn, title = t("Administrators"), onBack = { section = null }) { list ->
                items(list, key = { it.id }) { administrator -> AdministratorCard(administrator) }
            }
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(t("More"), style = MaterialTheme.typography.headlineSmall) }
            item {
                SectionCard(modifier = Modifier.fillMaxWidth().clickable { section = "invitations" }) {
                    Text(t("Invitations"), style = MaterialTheme.typography.titleMedium)
                    Text(t("Who has been invited, and whether they have set a password."), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (role == "SYSTEM_ADMIN") {
                item {
                    SectionCard(modifier = Modifier.fillMaxWidth().clickable { section = "administrators" }) {
                        Text(t("Administrators"), style = MaterialTheme.typography.titleMedium)
                        Text(t("Who administers the platform, each association and each organisation."), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                SectionCard {
                    Text(t("Your account"), style = MaterialTheme.typography.titleMedium)
                    Text(roleTitle(role), style = MaterialTheme.typography.bodyMedium)
                    container.auth.adminName?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    container.auth.adminScope?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            item {
                OutlinedButton(onClick = onSignOut) { Text(t("Sign out")) }
            }
        }
    }
}

/** A registration's account, farms and latest records, read only. */
@Composable
fun AdminRecordsScreen(viewModel: AdminLoadViewModel<MemberRecordsDto>, title: String, onNeedsSignIn: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.needsSignIn) {
        if (state.needsSignIn) onNeedsSignIn()
    }
    val records = state.value
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("← ${t("Back")}") } }
        item {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(t("Records and farms (read only)"), style = MaterialTheme.typography.bodySmall)
        }
        if (records == null) {
            item {
                if (state.loading) CircularProgressIndicator() else state.message?.let { Text(it) }
            }
        } else {
            records.account?.let { account ->
                item {
                    SectionCard {
                        Text(t("Account"), style = MaterialTheme.typography.titleSmall)
                        InfoRow(t("Status"), account.status)
                        InfoRow(t("Last sign-in"), dayOf(account.lastSignInAt))
                        InfoRow(t("Email confirmed"), if (account.emailVerified) t("Yes") else t("No"))
                        InfoRow(t("Two-step sign-in"), if (account.twoStep) t("On") else t("Off"))
                    }
                }
                if (account.team.isNotEmpty()) {
                    item {
                        SectionCard {
                            Text(t("Team"), style = MaterialTheme.typography.titleSmall)
                            account.team.forEach { mate ->
                                Text(
                                    listOfNotNull(mate.name, mate.relationship, mate.farm, mate.status).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
            if (records.farms.isEmpty()) {
                item { Text(t("No farms yet.")) }
            }
            items(records.farms, key = { it.id }) { farm -> FarmRecordsCard(farm) }
            if (records.activity.isNotEmpty()) {
                item { Text(t("Latest activity"), style = MaterialTheme.typography.titleMedium) }
                items(records.activity.take(20)) { entry ->
                    SectionCard {
                        Text(listOfNotNull(dayOf(entry.on), entry.farm).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        Text(entry.text, style = MaterialTheme.typography.bodyMedium)
                        entry.by?.let { Text("${t("By")} $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        state.message?.takeIf { records != null }?.let { item { Text(it) } }
        item {
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }
    }
}

@Composable
private fun FarmRecordsCard(farm: FarmRecordsDto) {
    SectionCard {
        Text(farm.name, style = MaterialTheme.typography.titleSmall)
        Text(
            listOfNotNull(farm.kind, farm.code, farm.location).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
        farm.lastRecordOn?.let { Text("${t("Last record")}: $it", style = MaterialTheme.typography.bodySmall) }
        farm.stats.forEach { stat ->
            Text(
                "${stat.label}: ${stat.value}" + (stat.sub?.let { " ($it)" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        farm.tables.forEach { table ->
            Text(table.title, style = MaterialTheme.typography.labelLarge)
            Text(table.columns.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            table.rows.take(10).forEach { row -> Text(row.joinToString(" · "), style = MaterialTheme.typography.bodyMedium) }
            if (table.total > 10) Text("${table.total} ${t("in all")}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun <T> LoadedListScreen(
    viewModel: AdminLoadViewModel<List<T>>,
    onNeedsSignIn: () -> Unit,
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.(List<T>) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.needsSignIn) {
        if (state.needsSignIn) onNeedsSignIn()
    }
    val list = state.value
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("← ${t("Back")}") } }
        item { Text(title, style = MaterialTheme.typography.headlineSmall) }
        if (state.notAllowed) {
            item { Text(t("Your role cannot see this list.")) }
        }
        if (list == null) {
            item { if (state.loading) CircularProgressIndicator() else state.message?.let { Text(it) } }
        } else {
            if (list.isEmpty()) item { Text(t("Nothing here yet.")) }
            content(list)
        }
        item {
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }
    }
}

@Composable
private fun InvitationCard(invitation: InvitationDto) {
    SectionCard {
        Text("${invitation.firstName} ${invitation.lastName}".trim(), style = MaterialTheme.typography.titleSmall)
        Text(
            listOfNotNull(roleTitle(invitation.role), invitation.association?.name).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val (text, tone) = invitationStatus(invitation.status)
            StatusChip(text, tone)
            Text("${t("Expires")} ${dayOf(invitation.expiresAt)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AdministratorCard(administrator: AdministratorDto) {
    SectionCard {
        Text("${administrator.firstName} ${administrator.lastName}".trim(), style = MaterialTheme.typography.titleSmall)
        Text(listOfNotNull(administrator.email, administrator.phone).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        administrator.roles.forEach { role ->
            Text(
                listOfNotNull(roleTitle(role.adminRole), role.association?.name, role.organisation?.name).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            "${t("Last sign-in")}: ${dayOf(administrator.lastSignInAt)}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

// ---------- small pieces ----------

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
}

/** Two numbers to a row, each in a box, like the web's figures. */
@Composable
private fun TileGrid(tiles: List<Pair<String, Int>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value) -> StatTile(label = label, value = value.toString(), modifier = Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Text("$label: $value", style = MaterialTheme.typography.bodyMedium)
}

private fun roleTitle(role: String?): String = when (role) {
    "SYSTEM_ADMIN" -> t("System administrator")
    "NATIONAL_ADMIN" -> t("National administrator")
    "ASSOCIATION_ADMIN" -> t("Association administrator")
    else -> ""
}

private fun invitationStatus(status: String?): Pair<String, ChipTone> = when (status) {
    "PENDING" -> t("Waiting for a password") to ChipTone.WAIT
    "ACCEPTED", "ACTIVE" -> t("Active") to ChipTone.OK
    "EXPIRED" -> t("Needs a new link") to ChipTone.BAD
    "REVOKED" -> t("Revoked") to ChipTone.BAD
    else -> (status ?: "") to ChipTone.NEUTRAL
}

/** The date part of an ISO-8601 time ("2026-11-20T10:15:00Z" → "2026-11-20"). */
private fun dayOf(value: String?): String = value?.take(10).orEmpty()
