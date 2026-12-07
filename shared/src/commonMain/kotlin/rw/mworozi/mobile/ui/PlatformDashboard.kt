package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.AdminAssociationRowDto
import rw.mworozi.mobile.net.PlatformOverviewDto

/**
 * The system administrator's dashboard, as the web's (mworozi-frontend dashboard-home, PlatformHome): the
 * administrators and pending invitations, what needs attention, and the platform. Under it, every association, to
 * open its workspace (the web's Associations → Open workspace). Shared by Android and iOS, from the copy saved on the
 * phone when offline.
 */
@Composable
fun PlatformDashboardScreen(
    overview: PlatformOverviewDto?,
    associations: List<AdminAssociationRowDto>?,
    loading: Boolean,
    fromCache: Boolean,
    message: String?,
    onRefresh: () -> Unit,
    onOpenAssociation: (code: String) -> Unit,
    quickActions: List<AdminPageLink> = emptyList(),
    onOpenPage: (String) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("System administrator"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Navy)
                Text(t("Dashboard"), fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
                DashMuted(if (fromCache) t("Saved on this phone. It updates when the phone is online.") else t("Whole platform · up to date"))
            }
        }
        message?.let { item { DashNote(it) } }
        // Every other screen, right here — not only under More (design D7's sidebar is always on screen; a
        // phone's bottom tabs are not, so the dashboard links to the same pages the More tab lists).
        if (quickActions.isNotEmpty()) item { DashQuickActions(quickActions, onOpenPage) }
        val o = overview
        if (o == null) {
            item {
                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) }
                } else {
                    DashNote(t("No connection, and nothing is saved on this phone yet. Connect once to load it."))
                }
            }
        } else {
            val a = o.administrators
            val i = o.invitations
            val c = o.coverage
            val v = o.vets
            item {
                DashPanel(t("Administrators")) {
                    DashTiles(
                        listOf(
                            DashTile(t("System administrators"), dashCount(a.system), ""),
                            DashTile(t("National administrators"), dashCount(a.national), ""),
                            DashTile(t("Association administrators"), dashCount(a.association), ""),
                            DashTile(t("Pending invitations"), dashCount(i.pending), if (i.expired > 0) "${dashCount(i.expired)} " + t("expired") else ""),
                        ),
                    )
                }
            }
            // What needs attention, as the web's list.
            val attention = buildList {
                c.associationsWithoutAdmin.forEach { add("${it.name} " + t("has no active administrator")) }
                c.organisationsWithoutAdmin.forEach { add("${it.name} " + t("has no active national administrator")) }
                if (i.expired > 0) add("${dashCount(i.expired)} " + t("invitations expired before being used"))
                if (a.suspended > 0) add("${dashCount(a.suspended)} " + t("administrators are suspended"))
                if (a.neverSignedIn > 0) add("${dashCount(a.neverSignedIn)} " + t("administrators have never signed in"))
                if (v.licenceExpired > 0) add("${dashCount(v.licenceExpired)} " + t("veterinarians have an expired licence"))
                if (v.invited > 0) add("${dashCount(v.invited)} " + t("veterinarians have not activated their account"))
            }
            item {
                DashPanel(t("Needs attention"), if (attention.isNotEmpty()) "${attention.size}" else null) {
                    if (attention.isEmpty()) DashMuted(t("Nothing needs attention."))
                    attention.forEach { line ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(7.dp).background(Color(0xFFF59E0B), CircleShape))
                            Text(line, fontSize = 13.sp, lineHeight = 18.sp, color = D3Ink)
                        }
                    }
                }
            }
            item {
                DashPanel(t("Platform")) {
                    DashTiles(
                        listOf(
                            DashTile(t("Associations"), dashCount(c.associationsActive), t("active, of") + " ${dashCount(c.associations)}"),
                            DashTile(t("National organisations"), dashCount(c.organisationsActive), ""),
                            DashTile(t("Value chains"), dashCount(o.catalogue.valueChains), "${dashCount(o.catalogue.actorTypes)} " + t("actor types")),
                            DashTile(t("Veterinarians"), dashCount(v.active), if (v.invited > 0) "${dashCount(v.invited)} " + t("invited") else ""),
                            DashTile(t("Farmers and businesses"), dashCount(o.accounts.farmersAndBusinesses), ""),
                            DashTile(t("Signed in, last 30 days"), dashCount(o.accounts.signedInLast30Days), ""),
                        ),
                    )
                }
            }
        }
        // Every association, to open its workspace.
        item {
            DashPanel(t("Associations"), t("Open an association's workspace as its administrators see it. Read-only.")) {
                when {
                    associations == null -> DashMuted(if (loading) t("Loading…") else t("Connect to the internet to see the associations."))
                    associations.isEmpty() -> DashMuted(t("No association is registered yet."))
                }
                associations.orEmpty().forEach { row ->
                    Column(
                        Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(row.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
                            if (row.active) DashBadge(t("Active"), DashTone.OK) else DashBadge(t("Turned off"), DashTone.PLAIN)
                        }
                        DashMuted(
                            listOf(sectorWord(row.category), "${dashCount(row.members)} " + t("members"), "${dashCount(row.admins)} " + t("administrators"))
                                .joinToString(" · "),
                        )
                        if (row.active) DashLink(t("Open workspace") + " ›") { onOpenAssociation(row.code) }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (loading) t("Loading…") else t("Refresh"), enabled = !loading, onClick = onRefresh)
            }
        }
    }
}

private fun sectorWord(category: String): String = when (category.lowercase()) {
    "poultry" -> t("Poultry")
    "piggery" -> t("Piggery")
    "apiculture" -> t("Beekeeping")
    else -> category
}
