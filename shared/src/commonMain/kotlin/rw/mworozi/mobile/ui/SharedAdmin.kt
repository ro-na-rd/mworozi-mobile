package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import rw.mworozi.mobile.i18n.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.data.CachedValue
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.net.AdminAssociationRowDto
import rw.mworozi.mobile.net.AnchorFarmerDto
import rw.mworozi.mobile.net.AssociationOverviewDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.AuthRoleDto
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.AnchorCandidateDto
import rw.mworozi.mobile.net.AnchorScopeDto
import rw.mworozi.mobile.net.AssociationUserDto
import rw.mworozi.mobile.net.NewAssociationUserDto
import rw.mworozi.mobile.net.DashboardDto
import rw.mworozi.mobile.net.ImportResultDto
import rw.mworozi.mobile.net.MemberDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewAnchorDto
import rw.mworozi.mobile.net.SectorPageDto
import rw.mworozi.mobile.net.SwitchRoleDto

// The administrator's screens for the shared UI (iOS), as the Android app shows them (AdminPanels.kt,
// AdminAssociations.kt): a bottom bar with Dashboard, Review, Members and More. Every answer from the server is saved
// on the phone, so the last one shows when the phone is offline.

internal val AdminInk = Color(0xFF09090B)
internal val AdminMuted = Color(0xFF71717A)
internal val AdminLine = Color(0xFFE4E4E7)
internal val AdminBlue = Color(0xFF0789CF)
internal val AdminTileBackground = Color(0xFFFAFAFA)
internal val AdminCardShape = RoundedCornerShape(12.dp)

private const val TAB_DASHBOARD = 0
private const val TAB_REVIEW = 1
private const val TAB_MEMBERS = 2
private const val TAB_MORE = 3

/** The scope of an association a system administrator looks into, read-only: "view:<code>". Else a role id. */
internal const val VIEW_PREFIX = "view:"

/** A page listed on the More tab: its [id] (what opens it), [title] and a one-line [description]. */
// Public (not internal): AssociationDashboardScreen and PlatformDashboardScreen, used by the legacy app module too,
// take a list of these for the Dashboard tab's "Pages" shortcut, so this type must be visible outside this module.
data class AdminPageLink(val id: String, val title: String, val description: String)

private const val SAVED_NOTE = "Saved on this phone. It updates when the phone is online."

// ---------- the saved copies ----------

/** The keys of every admin answer saved on this phone, so signing out can remove them all. */
private const val ADMIN_CACHE_INDEX = "admin.cache.index"
private const val ADMIN_ME_KEY = "admin.me"

/** Fetches with [cached] and remembers the key, so [clearAdminCache] can remove the copy at sign-out. */
internal suspend fun <T> adminCached(
    store: KeyValueStore,
    json: Json,
    key: String,
    serializer: KSerializer<T>,
    fetch: suspend () -> T,
): CachedValue<T> {
    val known = store.getString(ADMIN_CACHE_INDEX).orEmpty().split('\n').filter { it.isNotBlank() }
    if (key !in known) store.putString(ADMIN_CACHE_INDEX, (known + key).joinToString("\n"))
    return cached(key, serializer, store, json, fetch)
}

/** Who is signed in (GET /auth/me), from the server or the copy saved on this phone. */
internal suspend fun loadSignedInPerson(api: MworoziHttpApi, store: KeyValueStore, json: Json): CachedValue<AuthMeDto> =
    adminCached(store, json, ADMIN_ME_KEY, AuthMeDto.serializer()) { api.me() }

/** Removes every admin answer saved on this phone (at sign-out, or when the session has ended). */
internal fun clearAdminCache(store: KeyValueStore) {
    store.getString(ADMIN_CACHE_INDEX).orEmpty().split('\n').filter { it.isNotBlank() }.forEach(store::remove)
    store.remove(ADMIN_CACHE_INDEX)
    store.remove(ADMIN_ME_KEY)
}

// ---------- loading one thing from the server, or from the copy on this phone ----------

internal class AdminContext(
    val api: MworoziHttpApi,
    val store: KeyValueStore,
    val json: Json,
    val onSessionEnded: () -> Unit,
)

internal data class LoadState<T>(
    val loading: Boolean = true,
    val value: T? = null,
    val fromCache: Boolean = false,
    val message: String? = null,
    /** The role may not see this. */
    val notAllowed: Boolean = false,
)

internal class AdminLoad<T>(
    private val context: AdminContext,
    private val key: String,
    private val serializer: KSerializer<T>,
    private val fetch: suspend () -> T,
    private val scope: CoroutineScope,
) {
    var state by mutableStateOf(LoadState<T>())
        private set

    fun refresh() {
        if (!state.loading) scope.launch { load() }
    }

    suspend fun load() {
        state = state.copy(loading = true, message = null)
        state = try {
            val loaded = adminCached(context.store, context.json, key, serializer, fetch)
            LoadState(loading = false, value = loaded.value, fromCache = loaded.fromCache)
        } catch (e: ResponseException) {
            when (e.response.status.value) {
                401 -> {
                    context.onSessionEnded()
                    state.copy(loading = false)
                }
                403 -> state.copy(loading = false, notAllowed = true)
                404 -> state.copy(loading = false, message = "This is not in your area, or no longer exists.")
                else -> state.copy(loading = false, message = "The server is not available. Try again later.")
            }
        } catch (e: IOException) {
            state.copy(
                loading = false,
                message = if (state.value == null) "No connection, and nothing is saved on this phone yet. Connect once to load it." else null,
            )
        } catch (e: SerializationException) {
            state.copy(loading = false, message = "The server sent an answer the app does not understand.")
        }
    }
}

@Composable
internal fun <T> rememberAdminLoad(
    context: AdminContext,
    key: String,
    serializer: KSerializer<T>,
    fetch: suspend () -> T,
): AdminLoad<T> {
    val scope = rememberCoroutineScope()
    val load = remember(key) { AdminLoad(context, key, serializer, fetch, scope) }
    LaunchedEffect(load) { load.load() }
    return load
}

// ---------- the admin home ----------

/**
 * The administrator's home: Dashboard, Review, Members and More at the bottom. [me] is who is signed in;
 * [onMeChanged] gets the answer after a switch to another role.
 */
@Composable
internal fun SharedAdminHome(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    me: AuthMeDto,
    onMeChanged: (AuthMeDto) -> Unit,
    onSessionEnded: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = remember(api, store, json) { AdminContext(api, store, json, onSessionEnded) }
    var tab by remember { mutableStateOf(TAB_DASHBOARD) }
    // The association workspace opened from the dashboard ("view:<code>" or a role id), and a list opened in it.
    var openedScope by remember { mutableStateOf<String?>(null) }
    var openedList by remember { mutableStateOf<Pair<String, String>?>(null) }
    var membersFilter by remember { mutableStateOf<String?>(null) }
    // A registration opened from Review or Members (Approve / Reject), and a page opened from More.
    var openMember by remember { mutableStateOf<String?>(null) }
    var openPage by remember { mutableStateOf<String?>(null) }
    val canDecide = me.access != "VIEWER"

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.White)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (openPage == "add-member") {
                AssociationAddMemberPage(context, me) { openPage = null }
            } else if (openPage == "anchors") {
                AnchorManagementScreen(context.api) { openPage = null }
            } else when (tab) {
                TAB_DASHBOARD -> {
                    val scope = openedScope
                    val list = openedList
                    // An association administrator's home is their association's dashboard (design D3).
                    val ownAssociation = me.adminRole == "ASSOCIATION_ADMIN"
                    val ownScope = me.activeRoleId ?: "own"
                    when {
                        // The association's own value-chain lists, with their row actions (suspend, activation links…).
                        scope == null && ownAssociation && list != null -> AssociationOperationsPage(
                            context = context,
                            me = me,
                            kind = list.first,
                            title = list.second,
                            onBack = { openedList = null },
                            onOpenMember = { reference ->
                                openMember = reference
                                tab = TAB_MEMBERS
                            },
                        )
                        (scope != null || ownAssociation) && list != null -> SectorListScreen(
                            context = context,
                            scope = scope ?: ownScope,
                            kind = list.first,
                            title = list.second,
                            onBack = { openedList = null },
                        )
                        scope != null -> AssociationWorkspace(
                            context = context,
                            scope = scope,
                            onOpenList = { kind, title -> openedList = kind to title },
                            onBack = { openedScope = null; openedList = null },
                        )
                        ownAssociation -> AssociationWorkspace(
                            context = context,
                            scope = ownScope,
                            onOpenList = { kind, title -> openedList = kind to title },
                            onBack = null,
                            onReview = if (me.access != "VIEWER") ({ tab = TAB_REVIEW }) else null,
                            onManageAnchors = if (me.access != "VIEWER") ({ openPage = "anchors" }) else null,
                            quickActions = associationQuickActions(me),
                            onOpenPage = { openPage = it; tab = TAB_MORE },
                        )
                        me.adminRole == "NATIONAL_ADMIN" -> NationalDashboardScreen(
                            context = context,
                            me = me,
                            onOpenPage = { page ->
                                // The dashboard's tiles open the national pages on the More tab.
                                openPage = page
                                tab = TAB_MORE
                            },
                        )
                        else -> DashboardScreen(
                            context = context,
                            me = me,
                            onMeChanged = onMeChanged,
                            onOpen = { openedScope = it; openedList = null },
                            onOpenPage = { openPage = it; tab = TAB_MORE },
                        )
                    }
                }
                TAB_REVIEW, TAB_MEMBERS -> if (me.adminRole == "NATIONAL_ADMIN") {
                    // RAB decides registrations of farmers outside an association, and manages those farmers.
                    if (tab == TAB_REVIEW) NationalRegistrationsScreen(context, me) else NationalFarmersScreen(context, me)
                } else {
                    val opened = openMember
                    if (opened != null) {
                        MemberReviewScreen(
                            api = context.api,
                            reference = opened,
                            canDecide = canDecide,
                            canManageMembers = me.adminRole == "ASSOCIATION_ADMIN" && me.access != "VIEWER",
                            onBack = { openMember = null },
                            onDecided = {},
                            onSessionEnded = context.onSessionEnded,
                        )
                    } else if (tab == TAB_REVIEW) {
                        MembersScreen(
                            context = context,
                            me = me,
                            title = "Review registrations",
                            subtitle = "Registrations waiting for a decision. Open one to approve or reject it.",
                            status = "SUBMITTED",
                            onStatusChange = null,
                            onOpen = { openMember = it },
                        )
                    } else {
                        MembersScreen(
                            context = context,
                            me = me,
                            title = "Members",
                            subtitle = "Every registration in your area.",
                            status = membersFilter,
                            onStatusChange = { membersFilter = it },
                            onOpen = { openMember = it },
                            onAddMember = if (me.adminRole == "ASSOCIATION_ADMIN" && me.access != "VIEWER") {
                                { openPage = "add-member" }
                            } else null,
                        )
                    }
                }
                else -> when (openPage) {
                    "invitations" -> InvitationsPage(context, me) { openPage = null }
                    "cooperatives" -> AssociationCooperativesPage(context.api) { openPage = null }
                    "association-users" -> AssociationUsersScreen(context.api) { openPage = null }
                    "vet-requests" -> AssociationVetRequestsPage(
                        api = context.api,
                        canManage = me.access != "VIEWER",
                        onBack = { openPage = null },
                    )
                    "trainings" -> AssociationTrainingsPage(
                        api = context.api,
                        canManage = me.access != "VIEWER",
                        onBack = { openPage = null },
                    )
                    "communication" -> AssociationCommunicationPage(
                        api = context.api,
                        canManage = me.access != "VIEWER",
                        onBack = { openPage = null },
                    )
                    "member-import" -> AssociationMemberImportPage(
                        api = context.api,
                        onBack = { openPage = null },
                    )
                    "association-settings" -> AssociationSettingsPage(
                        api = context.api,
                        canManage = me.access == "ADMIN",
                        onBack = { openPage = null },
                    )
                    "services" -> AssociationServicesPage(
                        api = context.api,
                        canManage = me.access != "VIEWER",
                        onBack = { openPage = null },
                        onOpenVetRequests = { openPage = "vet-requests" },
                        onOpenTrainings = { openPage = "trainings" },
                    )
                    "reports" -> ReportsLibraryPage(
                        context = context,
                        readOnly = me.access == "VIEWER",
                        onBack = { openPage = null },
                    )
                    "report-runs" -> AdminReportsPage(
                        api = context.api,
                        canManage = me.access != "VIEWER",
                        onBack = { openPage = null },
                    )
                    "account" -> AdminAccountPage(context, me) { openPage = null }
                    "notifications" -> MyNotificationsPage(context) { openPage = null }
                    else -> {
                        val page = openPage
                        if (page != null && isRolePage(me, page)) {
                            RolePage(
                                context = context,
                                me = me,
                                page = page,
                                onOpenPage = { openPage = it },
                                onBack = { openPage = null },
                                onOpenMember = { reference ->
                                    openMember = reference
                                    openPage = null
                                    tab = TAB_MEMBERS
                                },
                            )
                        } else {
                            MoreScreen(me = me, server = api.serverName, onSignOut = onSignOut, onOpenPage = { openPage = it })
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = AdminLine)
        NavigationBar(
            containerColor = Color.White,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        ) {
            listOf(
                TAB_DASHBOARD to "Dashboard",
                TAB_REVIEW to "Review",
                TAB_MEMBERS to "Members",
                TAB_MORE to "More",
            ).forEach { (value, label) ->
                NavigationBarItem(
                    selected = tab == value,
                    onClick = {
                        // Tapping Dashboard again goes back to the dashboard itself.
                        if (tab == value && value == TAB_DASHBOARD) {
                            openedScope = null
                            openedList = null
                        }
                        if (tab == value) {
                            openMember = null
                            openPage = null
                        }
                        tab = value
                    },
                    icon = { TabIcon(value) },
                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AdminBlue,
                        selectedTextColor = AdminBlue,
                        indicatorColor = AdminBlue.copy(alpha = 0.10f),
                        unselectedIconColor = AdminMuted,
                        unselectedTextColor = AdminMuted,
                    ),
                )
            }
        }
    }
}

// ---------- Dashboard ----------

@Composable
private fun DashboardScreen(
    context: AdminContext,
    me: AuthMeDto,
    onMeChanged: (AuthMeDto) -> Unit,
    onOpen: (String) -> Unit,
    onOpenPage: (String) -> Unit = {},
) {
    val isSystem = me.adminRole == "SYSTEM_ADMIN"
    // A system administrator: the web's platform dashboard, with every association to open.
    if (isSystem) {
        val platform = rememberAdminLoad(context, "admin.platform", rw.mworozi.mobile.net.PlatformOverviewDto.serializer()) {
            context.api.platform()
        }
        val rows = rememberAdminLoad(context, "admin.associations", ListSerializer(AdminAssociationRowDto.serializer())) {
            context.api.adminAssociations()
        }
        val ps = platform.state
        PlatformDashboardScreen(
            overview = ps.value,
            associations = rows.state.value,
            loading = ps.loading || rows.state.loading,
            fromCache = ps.fromCache,
            message = if (ps.notAllowed) "Your role cannot see the platform dashboard." else ps.message,
            onRefresh = {
                platform.refresh()
                rows.refresh()
            },
            onOpenAssociation = { code -> onOpen(VIEW_PREFIX + code) },
            quickActions = systemQuickActions(me),
            onOpenPage = onOpenPage,
        )
        return
    }
    val dashboard = rememberAdminLoad(
        context,
        "admin.dashboard.${me.activeRoleId ?: me.adminRole.orEmpty()}",
        DashboardDto.serializer(),
    ) { context.api.dashboard() }
    val associations = if (isSystem) {
        rememberAdminLoad(
            context,
            "admin.associations",
            ListSerializer(AdminAssociationRowDto.serializer()),
        ) { context.api.adminAssociations() }
    } else {
        null
    }
    val coroutines = rememberCoroutineScope()
    var switching by remember { mutableStateOf<String?>(null) }
    var switchMessage by remember { mutableStateOf<String?>(null) }

    val state = dashboard.state
    val d = state.value
    AdminList {
        item {
            ScreenTitle(
                "Dashboard",
                when {
                    isSystem || d?.scope == "PLATFORM" -> "Whole platform"
                    else -> d?.association?.name ?: me.association?.name ?: me.organisation?.name ?: "Your association"
                },
            )
        }
        if (state.fromCache) item { SavedNote() }
        if (state.notAllowed) item { MutedText("Your role cannot see the dashboard.") }
        if (d == null) {
            item { LoadingOrMessage(state) }
        } else {
            item { SectionTitle("Registrations") }
            item {
                TileGrid(
                    listOf(
                        "Waiting for review" to d.registrations.submitted.toString(),
                        "Approved" to d.registrations.approved.toString(),
                        "Rejected" to d.registrations.rejected.toString(),
                    ),
                )
            }
            item { SectionTitle("People") }
            item {
                TileGrid(
                    listOf(
                        "Farmers and businesses" to d.users.farmers.toString(),
                        "Association administrators" to d.users.associationAdmins.toString(),
                        "System administrators" to d.users.systemAdmins.toString(),
                    ),
                )
            }
            item { SectionTitle("Invitations") }
            item {
                TileGrid(
                    listOf(
                        "Waiting for a password" to d.invitations.pending.toString(),
                        "Active" to d.invitations.active.toString(),
                        "Need a new link" to d.invitations.expired.toString(),
                        "Revoked" to d.invitations.revoked.toString(),
                    ),
                )
            }
            d.associations?.let { a ->
                item { SectionTitle("Associations") }
                item { TileGrid(listOf("Active" to a.active.toString(), "All" to a.total.toString())) }
            }
        }

        // Open an association: every association for a system administrator, else the person's own roles.
        if (associations != null) {
            item {
                SectionTitle(
                    "Open an association",
                    "See an association's workspace as its administrators see it: dashboard, operations and farms. Read-only.",
                )
            }
            val a = associations.state
            val rows = a.value
            if (a.fromCache) item { SavedNote() }
            when {
                rows == null -> item {
                    if (a.loading) Spinner() else MutedText(a.message ?: "Connect to the internet to see the associations.")
                }
                rows.isEmpty() -> item { MutedText("No association is registered yet.") }
                else -> items(rows) { association ->
                    AdminCard {
                        Text(association.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                        MutedText(
                            listOf(
                                sectorName(association.category),
                                "${association.members} members",
                                "${association.admins} administrators",
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (association.active) StatusChip("Active", ChipKind.OK) else StatusChip("Turned off", ChipKind.NEUTRAL)
                            SecondaryButton("Open workspace", enabled = association.active) {
                                onOpen(VIEW_PREFIX + association.code)
                            }
                        }
                    }
                }
            }
        } else {
            val roles = me.roles.orEmpty().filter { it.association != null }
            item {
                SectionTitle(
                    "Open an association",
                    if (roles.size > 1) "You administer several associations. Opening one switches to it." else null,
                )
            }
            if (roles.isEmpty()) {
                item { MutedText("No association is linked to your account yet.") }
            }
            items(roles) { role ->
                OwnRoleCard(
                    role = role,
                    active = role.id == me.activeRoleId,
                    busy = switching,
                    onOpen = {
                        if (role.id == me.activeRoleId) {
                            onOpen(role.id)
                        } else {
                            switching = role.id
                            switchMessage = null
                            coroutines.launch {
                                try {
                                    val now = context.api.switchRole(SwitchRoleDto(role.id))
                                    context.store.putString(ADMIN_ME_KEY, context.json.encodeToString(AuthMeDto.serializer(), now))
                                    onMeChanged(now)
                                    onOpen(role.id)
                                } catch (e: ResponseException) {
                                    if (e.response.status.value == 401) context.onSessionEnded()
                                    else switchMessage = "This association could not be opened. Try again."
                                } catch (e: IOException) {
                                    switchMessage = "Connect to the internet to open another association."
                                } catch (e: SerializationException) {
                                    switchMessage = "The server sent an answer the app does not understand."
                                } finally {
                                    switching = null
                                }
                            }
                        }
                    },
                )
            }
            switchMessage?.let { message -> item { Text(message, fontSize = 13.sp, color = Color(0xFFB91C1C)) } }
        }

        if (d != null) {
            // The prototype's remaining sections. The server does not report these yet, so each says so.
            item { SectionTitle("Security, last 24 hours") }
            val security = d.security
            if (security != null) {
                item { TileGrid(listOf("Sign-ins" to security.signIns.toString(), "Failed sign-ins" to security.wrongPasswords.toString())) }
            } else {
                item { NotConnected("Sign-ins are shown for the whole platform, to system administrators.") }
            }
            item { NotConnected("Accounts locked after wrong codes are not counted yet.") }
            item { SectionTitle("Integrations (RESTful APIs)") }
            item { NotConnected("No external system is connected to the server yet.") }
            item { SectionTitle("Hosting, backup and disaster recovery") }
            item { NotConnected("Backup and restore status is not reported by the server yet.") }
            item { SectionTitle("Field devices and notifications") }
            item { NotConnected("Device sync, SMS and email counts are not reported yet. SMS is not connected.") }
            item { SectionTitle("Open incidents and defects by priority") }
            item { NotConnected("Incidents and defects are not recorded in the server yet.") }
        }
        item {
            RefreshButton(state.loading || associations?.state?.loading == true) {
                dashboard.refresh()
                associations?.refresh()
            }
        }
    }
}

@Composable
private fun OwnRoleCard(role: AuthRoleDto, active: Boolean, busy: String?, onOpen: () -> Unit) {
    AdminCard {
        Text(role.association?.name.orEmpty(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        MutedText(listOf(roleTitle(role.adminRole), accessName(role.access)).filter { it.isNotBlank() }.joinToString(" · "))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (active) StatusChip("In use", ChipKind.OK) else StatusChip("Not in use", ChipKind.NEUTRAL)
            SecondaryButton(if (busy == role.id) "Opening…" else "Open dashboard", enabled = busy == null, onClick = onOpen)
        }
    }
}

// ---------- an association's workspace ----------

/**
 * An association's dashboard, as the design's D3 and the web: the shared [AssociationDashboardScreen], with the
 * overview and the anchor farmers loaded here and kept on the phone for offline use. [onBack] is null on an
 * association administrator's own home.
 */
@Composable
private fun AssociationWorkspace(
    context: AdminContext,
    scope: String,
    onOpenList: (kind: String, title: String) -> Unit,
    onBack: (() -> Unit)?,
    onReview: (() -> Unit)? = null,
    onManageAnchors: (() -> Unit)? = null,
    quickActions: List<AdminPageLink> = emptyList(),
    onOpenPage: ((String) -> Unit)? = null,
) {
    val viewing = scope.takeIf { it.startsWith(VIEW_PREFIX) }?.removePrefix(VIEW_PREFIX)
    var mapPage by remember(scope) { mutableStateOf(false) }
    var months by remember { mutableStateOf(12) }
    val overview = rememberAdminLoad(context, "admin.overview.$scope.$months", AssociationOverviewDto.serializer()) {
        context.api.associationOverview(viewing, months)
    }
    val anchors = rememberAdminLoad(context, "admin.anchors.$scope", ListSerializer(AnchorFarmerDto.serializer())) {
        context.api.associationAnchors(viewing)
    }
    val s = overview.state
    val data = s.value
    if (mapPage && data != null) {
        AssociationMapPage(data) { mapPage = false }
    } else {
        AssociationDashboardScreen(
            state = AssociationDashboardState(
                data = data,
                anchors = anchors.state.value,
                loading = s.loading,
                fromCache = s.fromCache,
                message = if (s.notAllowed) "Your role cannot see this association." else s.message,
            ),
            months = months,
            onMonths = { months = it },
            onRefresh = {
                overview.refresh()
                anchors.refresh()
            },
            onOpenList = onOpenList,
            onBack = onBack,
            viewing = viewing != null,
            onReview = onReview,
            onManageAnchors = onManageAnchors,
            onOpenMap = { mapPage = true },
            quickActions = quickActions,
            onOpenPage = onOpenPage,
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AnchorManagementScreen(api: MworoziHttpApi, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val levels = listOf("PROVINCE", "DISTRICT", "SECTOR", "CELL")
    var anchors by remember { mutableStateOf<List<AnchorFarmerDto>?>(null) }
    var candidates by remember { mutableStateOf<List<AnchorCandidateDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var editingUserId by remember { mutableStateOf<String?>(null) }
    var candidateQuery by remember { mutableStateOf("") }
    var selectedUserId by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableStateOf("DISTRICT") }
    var parentPath by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var areaOptions by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var selectedAreaIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var areaLoading by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var removeUserId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val targetLevel = levels.indexOf(level).coerceAtLeast(0)
    val selectingParent = parentPath.size < targetLevel
    val formOpen = adding || editingUserId != null

    LaunchedEffect(refresh) {
        loading = true
        try {
            anchors = api.associationAnchors()
            message = null
        } catch (e: ResponseException) {
            message = "The anchor farmers could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            message = "Connect to the internet to manage anchor farmers."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(adding, candidateQuery) {
        if (adding) {
            delay(250)
            try {
                candidates = api.anchorCandidates(candidateQuery)
            } catch (e: ResponseException) {
                message = "Eligible members could not be loaded (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                message = "Connect to the internet to find eligible members."
            }
        }
    }

    LaunchedEffect(formOpen, level, parentPath) {
        if (!formOpen) {
            areaOptions = emptyList()
            areaLoading = false
            return@LaunchedEffect
        }
        areaLoading = true
        selectedAreaIds = emptySet()
        try {
            areaOptions = parentPath.lastOrNull()?.let { api.children(it.id) } ?: api.provinces()
            message = null
        } catch (e: ResponseException) {
            areaOptions = emptyList()
            message = "Areas could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            areaOptions = emptyList()
            message = "Connect to the internet to choose an area."
        } finally {
            areaLoading = false
        }
    }

    fun runAnchorAction(anchor: AnchorFarmerDto, action: String) {
        busy = true
        scope.launch {
            try {
                when (action) {
                    "SUSPEND" -> api.suspendAnchor(anchor.userId)
                    "REACTIVATE" -> api.reactivateAnchor(anchor.userId)
                    "REMOVE" -> api.removeAnchor(anchor.userId)
                }
                removeUserId = null
                message = "Anchor farmer updated."
                refresh++
            } catch (e: ResponseException) {
                message = "The change was rejected (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                message = "Connect to the internet to update this anchor farmer."
            } finally {
                busy = false
            }
        }
    }

    fun saveAnchor() {
        val userId = selectedUserId ?: editingUserId ?: return
        val areaIds = selectedAreaIds.toList()
        if (areaIds.isEmpty()) return
        busy = true
        scope.launch {
            try {
                if (editingUserId == null) {
                    api.addAnchor(NewAnchorDto(userId, level, areaIds))
                    message = "Anchor farmer added."
                } else {
                    api.updateAnchorScope(userId, AnchorScopeDto(level, areaIds))
                    message = "Anchor farmer's area updated."
                }
                adding = false
                editingUserId = null
                selectedUserId = null
                parentPath = emptyList()
                selectedAreaIds = emptySet()
                refresh++
            } catch (e: ResponseException) {
                message = "The change was rejected (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                message = "Connect to the internet to save this anchor farmer."
            } finally {
                busy = false
            }
        }
    }

    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Anchor farmers", "Choose approved members to support farmers in their area.") }
        message?.let { item { MutedText(it) } }
        if (formOpen) {
            item {
                AdminCard {
                    Text(if (adding) "Add an anchor farmer" else "Change area", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    if (adding) {
                        OutlinedTextField(
                            value = candidateQuery,
                            onValueChange = { candidateQuery = it },
                            label = { Text("Search eligible members") },
                            singleLine = true,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        candidates.forEach { candidate ->
                            AdminCard(onClick = { selectedUserId = candidate.userId }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = selectedUserId == candidate.userId,
                                        onCheckedChange = { selectedUserId = if (it) candidate.userId else null },
                                        enabled = !busy,
                                    )
                                    Column {
                                        Text(candidate.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                                        MutedText(listOfNotNull(candidate.farmerId, candidate.category, candidate.district).joinToString(" · "))
                                    }
                                }
                            }
                        }
                    }
                    Text("Area level", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        levels.forEach { value ->
                            FilterChip(
                                selected = level == value,
                                onClick = {
                                    level = value
                                    parentPath = emptyList()
                                    selectedAreaIds = emptySet()
                                },
                                label = { Text(value.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    if (parentPath.isNotEmpty()) {
                        Text("Within ${parentPath.joinToString(" / ") { it.name }}", fontSize = 13.sp, color = AdminMuted)
                        TextButton(onClick = { parentPath = parentPath.dropLast(1) }, enabled = !busy) {
                            Text("Change parent area")
                        }
                    }
                    when {
                        areaLoading -> CircularProgressIndicator()
                        areaOptions.isEmpty() -> MutedText("No areas are available at this level.")
                        selectingParent -> {
                            Text("Choose ${levels[parentPath.size].lowercase()}", fontSize = 14.sp, color = AdminInk)
                            areaOptions.forEach { area ->
                                AdminCard(onClick = { parentPath = parentPath + area }) {
                                    Text(area.name, fontSize = 14.sp, color = AdminInk)
                                }
                            }
                        }
                        else -> {
                            Text("Choose one or more ${level.lowercase()} areas", fontSize = 14.sp, color = AdminInk)
                            areaOptions.forEach { area ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = area.id in selectedAreaIds,
                                        onCheckedChange = { selected ->
                                            selectedAreaIds = if (selected) selectedAreaIds + area.id else selectedAreaIds - area.id
                                        },
                                        enabled = !busy,
                                    )
                                    Text(area.name, fontSize = 14.sp, color = AdminInk)
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = ::saveAnchor,
                        enabled = !busy && selectedAreaIds.isNotEmpty() && (editingUserId != null || selectedUserId != null),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (busy) "Saving…" else if (adding) "Add anchor farmer" else "Save area", color = AdminBlue)
                    }
                    TextButton(
                        onClick = {
                            adding = false
                            editingUserId = null
                            selectedUserId = null
                            parentPath = emptyList()
                            selectedAreaIds = emptySet()
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Cancel") }
                }
            }
        } else {
            item {
                OutlinedButton(
                    onClick = {
                        adding = true
                        editingUserId = null
                        selectedUserId = null
                        candidateQuery = ""
                        level = "DISTRICT"
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add anchor farmer", color = AdminBlue) }
            }
            if (anchors == null && loading) item { CircularProgressIndicator() }
            else if (anchors.isNullOrEmpty()) item { MutedText("No anchor farmers yet.") }
            items(anchors.orEmpty()) { anchor ->
                AdminCard {
                    Text(anchor.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText(
                        listOfNotNull(anchor.farmerId, anchor.category, anchor.district, anchor.sector)
                            .joinToString(" · "),
                    )
                    anchor.farm?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    StatusChip(anchor.status.orEmpty().ifBlank { "ACTIVE" }, if (anchor.status == "SUSPENDED") ChipKind.WAIT else ChipKind.OK)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            editingUserId = anchor.userId
                            selectedUserId = anchor.userId
                            level = "DISTRICT"
                            parentPath = emptyList()
                        }, enabled = !busy) { Text("Change area", color = AdminBlue) }
                        if (anchor.status == "SUSPENDED") {
                            OutlinedButton(onClick = { runAnchorAction(anchor, "REACTIVATE") }, enabled = !busy) {
                                Text("Reactivate", color = AdminBlue)
                            }
                        } else {
                            OutlinedButton(onClick = { runAnchorAction(anchor, "SUSPEND") }, enabled = !busy) {
                                Text("Suspend", color = AdminBlue)
                            }
                        }
                        OutlinedButton(onClick = { removeUserId = anchor.userId }, enabled = !busy) {
                            Text("Remove", color = Color(0xFFB91C1C))
                        }
                    }
                    if (removeUserId == anchor.userId) {
                        Text("Switch this anchor back to a normal member?", fontSize = 13.sp, color = AdminInk)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { runAnchorAction(anchor, "REMOVE") }, enabled = !busy) { Text("Confirm removal") }
                            TextButton(onClick = { removeUserId = null }, enabled = !busy) { Text("Cancel") }
                        }
                    }
                }
            }
        }
        item { RefreshButton(loading || busy) { refresh++ } }
    }
}

/** One list of the association's operations (e.g. broilers, breeding farms, beekeepers): each row's columns. */
@Composable
private fun SectorListScreen(
    context: AdminContext,
    scope: String,
    kind: String,
    title: String,
    onBack: () -> Unit,
) {
    val viewing = scope.takeIf { it.startsWith(VIEW_PREFIX) }?.removePrefix(VIEW_PREFIX)
    val sector = rememberAdminLoad(context, "admin.sector.$scope.$kind", SectorPageDto.serializer()) {
        context.api.sectorPage(kind, viewing)
    }
    val state = sector.state
    val page = state.value
    val columns = page?.columns.orEmpty()
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle(page?.title?.takeIf { it.isNotBlank() } ?: title, page?.sub?.takeIf { it.isNotBlank() }) }
        if (viewing != null) item { ViewingNote() }
        if (state.fromCache) item { SavedNote() }
        if (state.notAllowed) item { MutedText("Your role cannot see this list.") }
        if (page == null) {
            item { LoadingOrMessage(state) }
        } else {
            val rows = page.rows.orEmpty()
            if (rows.isEmpty()) item { MutedText("Nothing here yet.") }
            items(rows) { row ->
                AdminCard {
                    // The first column names the row (the farm or business); the others follow as label: value.
                    val first = columns.firstOrNull()
                    Text(
                        first?.let { jsonText(row.values[it.key]) }?.ifBlank { null } ?: row.reference.orEmpty(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AdminInk,
                    )
                    columns.drop(1).forEach { column ->
                        val value = jsonText(row.values[column.key])
                        if (value.isNotBlank()) LabelValue(column.title, value)
                    }
                    when {
                        row.suspended -> StatusChip("Suspended", ChipKind.BAD)
                        row.pendingActivation -> StatusChip("Waiting for activation", ChipKind.WAIT)
                    }
                }
            }
            page.foot?.takeIf { it.isNotBlank() }?.let { item { MutedText(it) } }
        }
        item { RefreshButton(state.loading) { sector.refresh() } }
    }
}

@Composable
internal fun ViewingNote() {
    Box(
        Modifier
            .fillMaxWidth()
            .background(AdminBlue.copy(alpha = 0.06f), AdminCardShape)
            .border(BorderStroke(1.dp, AdminBlue.copy(alpha = 0.25f)), AdminCardShape)
            .padding(14.dp),
    ) {
        Text(
            "You are viewing this association as a system administrator. Everything here is read-only.",
            fontSize = 14.sp,
            color = Color(0xFF05729F),
        )
    }
}

// ---------- Review and Members ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MembersScreen(
    context: AdminContext,
    me: AuthMeDto,
    title: String,
    subtitle: String,
    status: String?,
    onStatusChange: ((String?) -> Unit)?,
    onOpen: (String) -> Unit,
    onAddMember: (() -> Unit)? = null,
) {
    val members = rememberAdminLoad(
        context,
        "admin.members.${me.activeRoleId ?: me.adminRole.orEmpty()}.${status ?: "ALL"}",
        ListSerializer(MemberDto.serializer()),
    ) { context.api.adminMembers(status) }
    val state = members.state
    val list = state.value
    AdminList {
        item { ScreenTitle(title, subtitle) }
        onAddMember?.let { addMember ->
            item {
                OutlinedButton(onClick = addMember, modifier = Modifier.fillMaxWidth()) {
                    Text("Add a member", fontWeight = FontWeight.SemiBold, color = AdminBlue)
                }
            }
        }
        if (onStatusChange != null) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "All", "SUBMITTED" to "To review", "APPROVED" to "Approved", "REJECTED" to "Rejected").forEach { (value, label) ->
                        FilterChip(
                            selected = status == value,
                            onClick = { onStatusChange(value) },
                            label = { Text(label, fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
                                selectedLabelColor = AdminBlue,
                                labelColor = AdminInk,
                            ),
                        )
                    }
                }
            }
        }
        if (state.fromCache) item { SavedNote() }
        if (state.notAllowed) item { MutedText("Your role cannot see this list.") }
        if (list == null) {
            item { LoadingOrMessage(state) }
        } else {
            if (list.isEmpty()) {
                item { MutedText(if (status == "SUBMITTED") "Nothing is waiting for review." else "Nothing here yet.") }
            } else {
                item { MutedText("${list.size} registration${if (list.size == 1) "" else "s"}") }
            }
            items(list) { member -> MemberCard(member) { onOpen(member.reference) } }
        }
        item { RefreshButton(state.loading) { members.refresh() } }
    }
}

@Composable
private fun MemberCard(member: MemberDto, onClick: () -> Unit) {
    AdminCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${member.firstName} ${member.lastName}".trim().ifBlank { member.reference },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = AdminInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            StatusChip(statusLabel(member.status), statusKind(member.status))
        }
        member.phone?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 14.sp, color = AdminInk) }
        val roleLine = listOfNotNull(member.role?.title, member.association?.name ?: member.associationName)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        if (roleLine.isNotBlank()) MutedText(roleLine)
        val dateLine = listOfNotNull(
            member.reference.takeIf { it.isNotBlank() },
            member.submittedAt?.let { "Submitted ${dayOf(it)}" },
            member.decidedAt?.let { "Decided ${dayOf(it)}" },
        ).joinToString(" · ")
        if (dateLine.isNotBlank()) MutedText(dateLine)
        if (member.pendingSites > 0) {
            Text("${member.pendingSites} farm(s) waiting for a decision", fontSize = 14.sp, color = AdminBlue)
        }
        member.decisionNote?.takeIf { it.isNotBlank() }?.let { MutedText("Note: $it") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssociationUsersScreen(api: MworoziHttpApi, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val accessOptions = listOf("ADMIN", "MEMBERSHIP", "DATA_CLERK", "VIEWER")
    var users by remember { mutableStateOf<List<AssociationUserDto>?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf(false) }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var access by remember { mutableStateOf("MEMBERSHIP") }
    var removeUserId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        try {
            users = api.associationUsers()
            message = null
        } catch (e: ResponseException) {
            message = "Association users could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            message = "Connect to the internet to manage association users."
        } finally {
            loading = false
        }
    }

    fun performAction(success: String, onSuccess: () -> Unit = {}, action: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                action()
                message = success
                onSuccess()
                refresh++
            } catch (e: ResponseException) {
                message = "The change was rejected (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                message = "Connect to the internet to save this change."
            } finally {
                busy = false
            }
        }
    }

    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Association users & roles", "Access changes are enforced by the server and recorded in its audit trail.") }
        message?.let { item { MutedText(it) } }
        if (inviting) {
            item {
                AdminCard {
                    Text("Invite a colleague", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    OutlinedTextField(firstName, { firstName = it }, label = { Text("First name") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(lastName, { lastName = it }, label = { Text("Last name") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    Text("Access", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        accessOptions.forEach { option ->
                            FilterChip(
                                selected = access == option,
                                onClick = { access = option },
                                label = { Text(option.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }) },
                                enabled = !busy,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            performAction(
                                success = "Invitation sent.",
                                onSuccess = {
                                    inviting = false
                                    firstName = ""
                                    lastName = ""
                                    phone = ""
                                    email = ""
                                },
                            ) {
                                api.inviteAssociationUser(
                                    NewAssociationUserDto(
                                        firstName = firstName.trim(),
                                        lastName = lastName.trim(),
                                        phone = phone.trim(),
                                        email = email.trim(),
                                        access = access,
                                    ),
                                )
                            }
                        },
                        enabled = !busy && firstName.isNotBlank() && lastName.isNotBlank() && phone.isNotBlank() && email.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "Sending…" else "Send invitation", color = AdminBlue) }
                    TextButton(onClick = { inviting = false }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancel")
                    }
                }
            }
        } else {
            item {
                OutlinedButton(onClick = { inviting = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Invite a colleague", color = AdminBlue)
                }
            }
            if (users == null && loading) item { CircularProgressIndicator() }
            else if (users.isNullOrEmpty()) item { MutedText("No association users yet.") }
            items(users.orEmpty()) { user ->
                AdminCard {
                    Text(user.name.ifBlank { user.email }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText(listOfNotNull(user.email.takeIf { it.isNotBlank() }, user.phone.takeIf { it.isNotBlank() }).joinToString(" · "))
                    MutedText(user.canDo.ifBlank { user.role })
                    StatusChip(
                        user.status.ifBlank { user.access },
                        when (user.status) {
                            "ACTIVE" -> ChipKind.OK
                            "INVITED" -> ChipKind.WAIT
                            "SUSPENDED", "EXPIRED" -> ChipKind.NEUTRAL
                            else -> ChipKind.NEUTRAL
                        },
                    )
                    if (!user.you && user.status != "INVITED" && user.userId.isNotBlank()) {
                        Text("Access level", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            accessOptions.forEach { option ->
                                FilterChip(
                                    selected = user.access == option,
                                    onClick = {
                                        if (user.access != option) {
                                            performAction("Access updated.") {
                                                api.changeAssociationUserAccess(user.userId, option)
                                            }
                                        }
                                    },
                                    label = { Text(option.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }) },
                                    enabled = !busy,
                                )
                            }
                        }
                        OutlinedButton(onClick = { removeUserId = user.userId }, enabled = !busy) {
                            Text("Remove access", color = Color(0xFFB91C1C))
                        }
                        if (removeUserId == user.userId) {
                            Text("Remove this person's access to the association?", fontSize = 13.sp, color = AdminInk)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        performAction("Access removed.") { api.removeAssociationUser(user.userId) }
                                        removeUserId = null
                                    },
                                    enabled = !busy,
                                ) { Text("Confirm") }
                                TextButton(onClick = { removeUserId = null }, enabled = !busy) { Text("Cancel") }
                            }
                        }
                    }
                }
            }
        }
        item { RefreshButton(loading || busy) { refresh++ } }
    }
}

// ---------- More ----------

@Composable
private fun MoreScreen(me: AuthMeDto, server: String, onSignOut: () -> Unit, onOpenPage: (String) -> Unit) {
    AdminList {
        item { ScreenTitle("More", null) }
        item {
            AdminCard {
                Text("Your account", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
                Text(
                    "${me.firstName} ${me.lastName}".trim().ifBlank { "Administrator" },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AdminInk,
                )
                Text(roleTitle(me.adminRole), fontSize = 14.sp, color = AdminInk)
                val scope = when (me.adminRole) {
                    "SYSTEM_ADMIN" -> "Whole platform"
                    else -> me.association?.name ?: me.organisation?.name
                }
                scope?.let { MutedText(it) }
                accessName(me.access).takeIf { it.isNotBlank() }?.let { MutedText("Access: $it") }
                MutedText("Server: $server")
            }
        }
        items(roleMorePages(me)) { link ->
            AdminCard(onClick = { onOpenPage(link.id) }) {
                Text(link.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                MutedText(link.description)
            }
        }
        // The web exposes invitations to platform and association administrators, not national administrators.
        if (me.adminRole == "SYSTEM_ADMIN" || me.adminRole == "ASSOCIATION_ADMIN") {
            item {
                AdminCard(onClick = { onOpenPage("invitations") }) {
                    Text("Invitations", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Invite an administrator, resend or revoke an invitation.")
                }
            }
        }
        if (me.adminRole == "SYSTEM_ADMIN") {
            item {
                AdminCard(onClick = { onOpenPage("cooperatives") }) {
                    Text("Associations & cooperatives", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Add, edit, turn off or remove associations, unions and cooperatives.")
                }
            }
        }
        if (me.adminRole == "ASSOCIATION_ADMIN") {
            if (me.access != "VIEWER") {
                item {
                    AdminCard(onClick = { onOpenPage("member-import") }) {
                        Text("Import members", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                        MutedText("Download, check and import an Excel member list.")
                    }
                }
            }
            item {
                AdminCard(onClick = { onOpenPage("services") }) {
                    Text("Services & extension", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Service delivery, veterinary providers, coverage gaps and materials.")
                }
            }
            item {
                AdminCard(onClick = { onOpenPage("vet-requests") }) {
                    Text("Veterinary requests", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Review member requests and assign an eligible vet.")
                }
            }
            item {
                AdminCard(onClick = { onOpenPage("trainings") }) {
                    Text("Extension & trainings", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Schedule training sessions and review registrations.")
                }
            }
            item {
                AdminCard(onClick = { onOpenPage("communication") }) {
                    Text("Communication", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Send messages to selected association member groups.")
                }
            }
        }
        if (me.adminRole == "ASSOCIATION_ADMIN" && me.access == "ADMIN") {
            item {
                AdminCard(onClick = { onOpenPage("association-settings") }) {
                    Text("Association settings", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Manage association lists and production rules.")
                }
            }
        }
        if (me.adminRole == "ASSOCIATION_ADMIN" && me.access == "ADMIN") {
            item {
                AdminCard(onClick = { onOpenPage("association-users") }) {
                    Text("Association users & roles", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Invite colleagues and manage their access to association records.")
                }
            }
        }
        item { SectionTitle("Reports, notifications and profile") }
        item {
            AdminCard(onClick = { onOpenPage("reports") }) {
                Text("Reports", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                MutedText("Reports made from the records each period: read, acknowledge, sign and share them.")
            }
        }
        if (me.adminRole == "SYSTEM_ADMIN") {
            item {
                AdminCard(onClick = { onOpenPage("report-runs") }) {
                    Text("Report runs", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    MutedText("Check the automatic report runs and generate reports for a period.")
                }
            }
        }
        item {
            AdminCard(onClick = { onOpenPage("notifications") }) {
                Text("Notifications", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                MutedText("Your alerts and updates: read, archive, and choose how you receive them.")
            }
        }
        item {
            AdminCard(onClick = { onOpenPage("account") }) {
                Text("My profile", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                MutedText("Your name, email, password, sign-in codes and where you are signed in.")
            }
        }
        val otherRoles = me.roles.orEmpty().filter { it.id != me.activeRoleId }
        if (otherRoles.isNotEmpty()) {
            item { SectionTitle("Your other roles", "Open them from the dashboard.") }
            items(otherRoles) { role ->
                AdminCard {
                    Text(
                        role.association?.name ?: role.organisation?.name ?: roleTitle(role.adminRole),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AdminInk,
                    )
                    MutedText(listOf(roleTitle(role.adminRole), accessName(role.access)).filter { it.isNotBlank() }.joinToString(" · "))
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, AdminLine),
            ) { Text("Sign out", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFFB91C1C)) }
        }
    }
}

// ---------- small pieces ----------

/** The one vertically scrolling container of a screen. */
@Composable
internal fun AdminList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.White),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun ScreenTitle(title: String, subtitle: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = AdminInk)
        subtitle?.let { Text(it, fontSize = 15.sp, color = AdminMuted) }
    }
}

@Composable
internal fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AdminInk)
        subtitle?.let { Text(it, fontSize = 13.sp, color = AdminMuted) }
    }
}

@Composable
internal fun MutedText(text: String) {
    Text(text, fontSize = 13.sp, color = AdminMuted)
}

@Composable
internal fun SavedNote() {
    Text(SAVED_NOTE, fontSize = 12.sp, color = AdminMuted)
}

@Composable
internal fun LabelValue(label: String, value: String) {
    Row {
        Text("$label: ", fontSize = 14.sp, color = AdminMuted)
        Text(value, fontSize = 14.sp, color = AdminInk, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
internal fun Spinner() {
    CircularProgressIndicator(Modifier.size(28.dp), color = AdminBlue, strokeWidth = 3.dp)
}

@Composable
internal fun <T> LoadingOrMessage(state: LoadState<T>) {
    when {
        state.loading -> Spinner()
        state.message != null -> MutedText(state.message)
        !state.notAllowed -> MutedText("Nothing here yet.")
    }
}

@Composable
internal fun AdminCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color.White, AdminCardShape)
            .border(BorderStroke(1.dp, AdminLine), AdminCardShape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** A number with a label, two to a row. */
@Composable
internal fun TileGrid(tiles: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value) -> StatTile(label = label, value = value, modifier = Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    action: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier
            .background(AdminTileBackground, AdminCardShape)
            .border(BorderStroke(1.dp, AdminLine), AdminCardShape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AdminMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AdminInk)
        sub?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = AdminMuted) }
        action?.let { Text(it, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AdminBlue) }
    }
}

/** A dashboard section whose figures the server does not report yet: it says so, instead of showing a number. */
@Composable
internal fun NotConnected(text: String) {
    AdminCard {
        Text("Not reported by the server yet", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
        MutedText(text)
    }
}

internal enum class ChipKind { OK, WAIT, BAD, NEUTRAL }

@Composable
internal fun StatusChip(text: String, kind: ChipKind) {
    val (background, foreground) = when (kind) {
        ChipKind.OK -> Color(0xFFDCF5E6) to Color(0xFF15803D)
        ChipKind.WAIT -> Color(0xFFFDF0DC) to Color(0xFFB45309)
        ChipKind.BAD -> Color(0xFFFDE7E7) to Color(0xFFB91C1C)
        ChipKind.NEUTRAL -> Color(0xFFF4F4F5) to Color(0xFF52525B)
    }
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = foreground,
        maxLines = 1,
        modifier = Modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
internal fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (enabled) AdminBlue else AdminLine),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AdminBlue, disabledContentColor = AdminMuted),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Text("← Back", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminBlue)
    }
}

@Composable
internal fun RefreshButton(loading: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = !loading,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, AdminLine),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AdminInk),
    ) { Text(if (loading) "Loading…" else "Refresh", fontSize = 15.sp, fontWeight = FontWeight.Medium) }
}

/** The bottom bar's icons, drawn so the shared code needs no icon library. */
@Composable
private fun TabIcon(tab: Int) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val s = size.minDimension
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            TAB_DASHBOARD -> {
                val gap = s * 0.12f
                val w = (s - gap) / 2f
                listOf(Offset(0f, 0f), Offset(w + gap, 0f), Offset(0f, w + gap), Offset(w + gap, w + gap)).forEach { o ->
                    drawRoundRect(color, o, Size(w, w), CornerRadius(s * 0.08f), style = stroke)
                }
            }
            TAB_REVIEW -> {
                val path = Path().apply {
                    moveTo(s * 0.12f, s * 0.52f)
                    lineTo(s * 0.40f, s * 0.80f)
                    lineTo(s * 0.90f, s * 0.22f)
                }
                drawPath(path, color, style = stroke)
            }
            TAB_MEMBERS -> {
                drawCircle(color, radius = s * 0.20f, center = Offset(s / 2f, s * 0.30f), style = stroke)
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(s * 0.14f, s * 0.62f),
                    size = Size(s * 0.72f, s * 0.60f),
                    style = stroke,
                )
            }
            else -> {
                listOf(0.25f, 0.5f, 0.75f).forEach { y ->
                    drawLine(color, Offset(s * 0.12f, s * y), Offset(s * 0.88f, s * y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
    }
}

/** A sector page value as text: numbers and words as they are, nothing for a value not recorded. */
internal fun jsonText(value: JsonElement?): String = when (value) {
    null, JsonNull -> ""
    is JsonPrimitive -> value.content
    else -> value.toString()
}

private fun sectorName(category: String): String = when (category.lowercase()) {
    "poultry" -> "Poultry"
    "piggery" -> "Piggery"
    "apiculture" -> "Apiculture"
    else -> category
}

internal fun roleTitle(role: String?): String = when (role) {
    "SYSTEM_ADMIN" -> "System administrator"
    "NATIONAL_ADMIN" -> "National administrator"
    "ASSOCIATION_ADMIN" -> "Association administrator"
    else -> role.orEmpty()
}

internal fun accessName(access: String?): String = when (access) {
    "ADMIN" -> "Full access"
    "MEMBERSHIP" -> "Membership"
    "DATA_CLERK" -> "Data clerk"
    "VIEWER" -> "Viewer"
    else -> access.orEmpty()
}

internal fun statusLabel(status: String): String = when (status.uppercase()) {
    "SUBMITTED" -> "To review"
    "APPROVED" -> "Approved"
    "REJECTED" -> "Rejected"
    "PENDING" -> "Pending"
    "ACTIVE" -> "Active"
    "SUSPENDED" -> "Suspended"
    else -> status.lowercase().replaceFirstChar { it.uppercase() }
}

internal fun statusKind(status: String): ChipKind = when (status.uppercase()) {
    "APPROVED", "ACTIVE" -> ChipKind.OK
    "SUBMITTED", "PENDING" -> ChipKind.WAIT
    "REJECTED", "SUSPENDED" -> ChipKind.BAD
    else -> ChipKind.NEUTRAL
}

/** The date part of an ISO-8601 time ("2026-11-20T10:15:00Z" → "2026-11-20"). */
internal fun dayOf(value: String): String = value.take(10)

/** Invitations, with the associations a system administrator can invite for. */
@Composable
private fun InvitationsPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val associations = if (me.adminRole == "SYSTEM_ADMIN") {
        rememberAdminLoad(context, "admin.associations", ListSerializer(AdminAssociationRowDto.serializer())) { context.api.adminAssociations() }.state.value.orEmpty()
    } else {
        emptyList()
    }
    InvitationsScreen(context.api, me, associations.filter { it.active }, onBack)
}

// ---------- the pages of each role's area ----------

/** The More tab's pages of the signed-in role: system configuration, the national portal, or the association's. */
internal fun roleMorePages(me: AuthMeDto): List<AdminPageLink> = when (me.adminRole) {
    "SYSTEM_ADMIN" -> systemMorePages(me)
    "ASSOCIATION_ADMIN" -> associationMorePages(me)
    "NATIONAL_ADMIN" -> nationalMorePages(me) +
        AdminPageLink(NATIONAL_VETS_PAGE, "Veterinarians", "Every veterinarian on the platform, their licences and work areas. View only.")
    else -> emptyList()
}

/** The national portal's veterinarians: the system administrator's list, view only, as on the web. */
private const val NATIONAL_VETS_PAGE = "national-vets"

/** Whether [page] is one of the role's pages, including pages opened with details ("national-map:district=12"). */
private fun isRolePage(me: AuthMeDto, page: String): Boolean = when (me.adminRole) {
    "NATIONAL_ADMIN" -> page.startsWith("national-")
    else -> roleMorePages(me).any { it.id == page }
}

/** Opens one of [roleMorePages]. */
@Composable
internal fun RolePage(
    context: AdminContext,
    me: AuthMeDto,
    page: String,
    onOpenPage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenMember: (String) -> Unit,
) {
    when (me.adminRole) {
        "ASSOCIATION_ADMIN" -> AssociationPage(context, me, page, onOpenPage, onBack, onOpenMember)
        "SYSTEM_ADMIN" -> SystemPage(context, me, page, onBack)
        "NATIONAL_ADMIN" -> if (page == NATIONAL_VETS_PAGE) {
            SystemPage(context, me.copy(access = "VIEWER"), "vets", onBack)
        } else {
            NationalPage(context, me, page, onOpenPage, onBack)
        }
        else -> LaunchedEffect(page) { onBack() }
    }
}
