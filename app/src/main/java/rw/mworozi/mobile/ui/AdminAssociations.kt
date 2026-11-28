package rw.mworozi.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.AdminAssociationRowDto
import rw.mworozi.mobile.net.AssociationFarmDto
import rw.mworozi.mobile.net.AssociationOverviewDto
import rw.mworozi.mobile.net.AuthRoleDto
import rw.mworozi.mobile.net.SectorPageDto
import java.io.IOException

/** The scope of an association a system administrator looks into, read-only: "view:<code>". */
private const val VIEW_PREFIX = "view:"

/**
 * The associations the signed-in administrator can open, under the dashboard:
 * - a system administrator sees every association and opens its workspace read-only (the web's Associations → Open
 *   workspace);
 * - an administrator of several associations switches to another of their roles, as the web's profile menu does.
 * [onOpen] gets the scope to show: "view:<code>" or a role id.
 */
@Composable
fun AssociationRolesSection(container: AppContainer, onOpen: (String) -> Unit) {
    if (container.auth.adminRole == "SYSTEM_ADMIN") {
        PlatformAssociations(container, onOpen)
    } else {
        OwnAssociationRoles(container, onOpen)
    }
}

/** Every association on the platform, from the server or the copy saved on this phone. */
@Composable
private fun PlatformAssociations(container: AppContainer, onOpen: (String) -> Unit) {
    val viewModel: AdminLoadViewModel<List<AdminAssociationRowDto>> = viewModel(
        key = "admin-associations",
        factory = AdminLoadViewModel.factory(container) { it.loadAdminAssociations() },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = state.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Open an association"), style = MaterialTheme.typography.titleMedium)
        Text(
            t("See an association's workspace as its administrators see it: dashboard, operations and farms. Read-only."),
            style = MaterialTheme.typography.bodySmall,
        )
        when {
            list == null && state.loading -> CircularProgressIndicator()
            list == null -> Text(state.message ?: t("Connect to the internet to see the associations."), style = MaterialTheme.typography.bodySmall)
            list.isEmpty() -> Text(t("No association is registered yet."), style = MaterialTheme.typography.bodySmall)
        }
        list?.forEach { association ->
            SectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(association.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOf(
                            sectorName(association.category),
                            "${association.members} ${t("members")}",
                            "${association.admins} ${t("administrators")}",
                            if (association.active) t("Active") else t("Turned off"),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(enabled = association.active, onClick = { onOpen(VIEW_PREFIX + association.code) }) {
                        Text(t("Open workspace"))
                    }
                }
            }
        }
    }
}

/** The person's own association roles: opening one switches the session to it. */
@Composable
private fun OwnAssociationRoles(container: AppContainer, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var roles by remember { mutableStateOf<List<AuthRoleDto>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            roles = container.api.me().roles.orEmpty().filter { it.association != null }
        } catch (e: IOException) {
            roles = emptyList()
            message = t("Connect to the internet to see your associations.")
        } catch (e: HttpException) {
            roles = emptyList()
            message = t("Your associations could not be read. Try again.")
        }
    }

    val list = roles
    // One association: the dashboard above is already its own.
    if (list != null && list.size <= 1 && message == null) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Your associations"), style = MaterialTheme.typography.titleMedium)
        if (list == null) {
            CircularProgressIndicator()
        } else if (list.isEmpty()) {
            Text(message ?: t("No association is linked to your account yet."), style = MaterialTheme.typography.bodySmall)
        }
        list?.forEach { role ->
            SectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(role.association?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull(roleName(role.adminRole), role.access).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        enabled = busy == null,
                        onClick = {
                            busy = role.id
                            message = null
                            scope.launch {
                                try {
                                    container.auth.switchRole(role.id)
                                    onOpen(role.id)
                                } catch (e: HttpException) {
                                    message = t("This association could not be opened. Try again.")
                                } catch (e: IOException) {
                                    message = t("Connect to the internet to open an association.")
                                } finally {
                                    busy = null
                                }
                            }
                        },
                    ) {
                        Text(if (busy == role.id) t("Opening…") else t("Open dashboard"))
                    }
                }
            }
        }
        message?.takeIf { list?.isNotEmpty() == true }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/**
 * An association's dashboard, as the web shows it: membership, operations (each opens its list) and farms.
 * [scope] is a role id, or "view:<code>" for a system administrator looking in, read-only.
 */
@Composable
fun AssociationOverviewScreen(
    container: AppContainer,
    scope: String,
    onNeedsSignIn: () -> Unit,
    onBack: () -> Unit,
) {
    val viewing = scope.takeIf { it.startsWith(VIEW_PREFIX) }?.removePrefix(VIEW_PREFIX)
    var openList by rememberSaveable(scope) { mutableStateOf<Pair<String, String>?>(null) }
    openList?.let { (kind, title) ->
        SectorListScreen(container, scope, viewing, kind, title, onNeedsSignIn, onBack = { openList = null })
        return
    }

    val viewModel: AdminLoadViewModel<AssociationOverviewDto> = viewModel(
        key = "admin-overview-$scope",
        factory = AdminLoadViewModel.factory(container) { it.loadAssociationOverview(scope, viewing) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.needsSignIn) {
        if (state.needsSignIn) onNeedsSignIn()
    }
    val d = state.value
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("← ${t("Back")}") } }
        item {
            Text(d?.association?.takeIf { it.isNotBlank() } ?: t("Association"), style = MaterialTheme.typography.headlineSmall)
        }
        if (viewing != null) item { ViewingNote() }
        if (d == null) {
            item {
                if (state.loading) CircularProgressIndicator() else Text(state.message ?: t("Nothing here yet."))
            }
        } else {
            d.category?.let { item { Text(sectorName(it), style = MaterialTheme.typography.bodySmall) } }
            if (state.fromCache) {
                item { Text(t("Saved on this phone. It updates when the phone is online."), style = MaterialTheme.typography.bodySmall) }
            }
            item { Text(t("Membership"), style = MaterialTheme.typography.titleMedium) }
            val m = d.membership
            items(
                listOf(
                    t("Members") to m.members.toString(),
                    t("Active") to "${m.active} (${m.activePct}%)",
                    t("New this quarter") to m.newThisQuarter.toString(),
                    t("Applicants") to m.applicants.toString(),
                    t("Waiting for activation") to m.pendingActivation.toString(),
                ),
            ) { (label, value) -> ValueCard(label, value) }
            val operations = d.operations.orEmpty()
            if (operations.isNotEmpty()) {
                item { Text(t("Operations"), style = MaterialTheme.typography.titleMedium) }
                items(operations) { op ->
                    // "review" is the registrations queue (the Review tab), not one of the operations lists.
                    val page = op.page?.takeIf { it.isNotBlank() && it != "review" }
                    ValueCard(
                        label = op.label,
                        value = op.value,
                        sub = listOfNotNull(op.sub, page?.let { t("Tap to see the list") }).joinToString(" · ").ifBlank { null },
                        onClick = page?.let { { openList = it to op.label } },
                    )
                }
            }
            val farms = d.farms.orEmpty()
            item { Text("${t("Farms")} (${farms.size})", style = MaterialTheme.typography.titleMedium) }
            if (farms.isEmpty()) item { Text(t("No farms yet.")) }
            items(farms, key = { it.siteId }) { farm -> FarmCard(farm) }
        }
        item {
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }
    }
}

/** One list of the association's operations (e.g. broilers, breeding farms, beekeepers), with the columns the web shows. */
@Composable
private fun SectorListScreen(
    container: AppContainer,
    scope: String,
    viewing: String?,
    kind: String,
    title: String,
    onNeedsSignIn: () -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: AdminLoadViewModel<SectorPageDto> = viewModel(
        key = "admin-sector-$scope-$kind",
        factory = AdminLoadViewModel.factory(container) { it.loadSectorPage(scope, kind, viewing) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.needsSignIn) {
        if (state.needsSignIn) onNeedsSignIn()
    }
    val page = state.value
    val columns = page?.columns.orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("← ${t("Back")}") } }
        item { Text(page?.title?.takeIf { it.isNotBlank() } ?: title, style = MaterialTheme.typography.headlineSmall) }
        page?.sub?.takeIf { it.isNotBlank() }?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }
        if (viewing != null) item { ViewingNote() }
        if (page == null) {
            item { if (state.loading) CircularProgressIndicator() else Text(state.message ?: t("Nothing here yet.")) }
        } else {
            if (state.fromCache) {
                item { Text(t("Saved on this phone. It updates when the phone is online."), style = MaterialTheme.typography.bodySmall) }
            }
            val rows = page.rows.orEmpty()
            if (rows.isEmpty()) item { Text(t("Nothing here yet.")) }
            items(rows) { row ->
                SectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // The first column names the row (the farm or business); the others follow as label and value.
                        val first = columns.firstOrNull()
                        Text(first?.let { text(row.values[it.key]) }?.ifBlank { null } ?: row.reference.orEmpty(), style = MaterialTheme.typography.titleMedium)
                        columns.drop(1).forEach { column ->
                            val value = text(row.values[column.key])
                            if (value.isNotBlank()) Text("${column.title}: $value", style = MaterialTheme.typography.bodySmall)
                        }
                        when {
                            row.suspended -> Text(t("Suspended"), style = MaterialTheme.typography.labelMedium)
                            row.pendingActivation -> Text(t("Waiting for activation"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            page.foot?.takeIf { it.isNotBlank() }?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }
        }
        item {
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.loading) {
                Text(if (state.loading) t("Loading…") else t("Refresh"))
            }
        }
    }
}

@Composable
private fun ViewingNote() {
    SectionCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            t("You are viewing this association as a system administrator. Everything here is read-only."),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ValueCard(label: String, value: String, sub: String? = null, onClick: (() -> Unit)? = null) {
    val modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }
    SectionCard(modifier = modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        sub?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(2.dp))
            Text(it, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun FarmCard(farm: AssociationFarmDto) {
    SectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(farm.name.ifBlank { farm.code.orEmpty() }, style = MaterialTheme.typography.titleMedium)
            val place = listOfNotNull(farm.owner, farm.district, farm.sector).filter { it.isNotBlank() }.joinToString(" · ")
            if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall)
            val detail = listOfNotNull(
                farm.production,
                farm.size,
                farm.animals?.let { "$it ${farm.animalsUnit.orEmpty()}".trim() },
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A sector page value as text: numbers and words as they are, nothing for a value not recorded. */
private fun text(value: kotlinx.serialization.json.JsonElement?): String = when (value) {
    null, JsonNull -> ""
    is JsonPrimitive -> value.content
    else -> value.toString()
}

private fun sectorName(category: String): String = when (category) {
    "poultry" -> t("Poultry")
    "piggery" -> t("Piggery")
    "apiculture" -> t("Apiculture")
    else -> category
}

private fun roleName(adminRole: String?): String = when (adminRole) {
    "ASSOCIATION_ADMIN" -> t("Association administrator")
    "SYSTEM_ADMIN" -> t("System administrator")
    "NATIONAL_ADMIN" -> t("National administrator")
    else -> adminRole.orEmpty()
}
