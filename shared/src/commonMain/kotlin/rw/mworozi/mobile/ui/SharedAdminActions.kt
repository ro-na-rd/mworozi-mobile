package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.AdminAssociationRowDto
import rw.mworozi.mobile.net.AdministratorDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.InvitationDto
import rw.mworozi.mobile.net.MemberDetailDto
import rw.mworozi.mobile.net.OperationalChangeDto
import rw.mworozi.mobile.net.MworoziHttpApi

/** The server's reason, as the web shows it ("message": "…" or ["…"]), else [fallback]. */
private suspend fun reasonOf(e: ResponseException, fallback: String): String =
    runCatching { e.response.bodyAsText() }.getOrNull()
        ?.let { Regex("\"message\"\\s*:\\s*\\[?\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
        ?: fallback

// ---------- a registration, with Approve and Reject (the web's member review page) ----------

/**
 * One registration: the person, the role, the association, the farms and the decision so far, with Approve and Reject
 * (with the reason the person is told) while it waits for review. [canDecide] is false for view-only access.
 */
@Composable
fun MemberReviewScreen(
    api: MworoziHttpApi,
    reference: String,
    canDecide: Boolean,
    canManageMembers: Boolean,
    onBack: () -> Unit,
    onDecided: () -> Unit,
    onSessionEnded: () -> Unit = {},
    /** Decisions are made on another screen (the national registrations): no "view only" note. */
    decidedElsewhere: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var member by remember(reference) { mutableStateOf<MemberDetailDto?>(null) }
    var operationalStatus by remember(reference) { mutableStateOf<String?>(null) }
    var loading by remember(reference) { mutableStateOf(true) }
    var message by remember(reference) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var rejecting by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var operationalTarget by remember(reference) { mutableStateOf<String?>(null) }
    var operationalReason by remember(reference) { mutableStateOf("") }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(reference, refresh) {
        loading = true
        try {
            val detail = api.adminMember(reference)
            member = detail
            operationalStatus = if (canManageMembers && detail.status == "APPROVED") {
                api.adminMemberRecords(reference).account?.operational ?: detail.operational
            } else detail.operational
            message = null
        } catch (e: ResponseException) {
            message = reasonOf(e, t("This registration could not be opened."))
        } catch (e: IOException) {
            message = t("Connect to the internet to open this registration.")
        }
        loading = false
    }

    fun decide(approve: Boolean) {
        busy = true
        message = null
        scope.launch {
            try {
                if (approve) api.approveMember(reference) else api.rejectMember(reference, note.trim())
                message = if (approve) "✓ " + t("Approved. The person is told by email.") else "✓ " + t("Rejected. The person is told why.")
                rejecting = false
                refresh++
                onDecided()
            } catch (e: ResponseException) {
                message = if (e.response.status.value == 409) t("Someone has already decided this registration.") else reasonOf(e, t("That did not work. Try again."))
            } catch (e: IOException) {
                message = t("Connect to the internet to decide.")
            }
            busy = false
        }
    }

    fun changeOperational(status: String) {
        busy = true
        message = null
        scope.launch {
            try {
                api.changeMemberOperational(
                    reference,
                    OperationalChangeDto(status = status, reason = operationalReason.trim().takeIf { it.isNotEmpty() }),
                )
                operationalTarget = null
                operationalReason = ""
                val detail = api.adminMember(reference)
                member = detail
                operationalStatus = api.adminMemberRecords(reference).account?.operational ?: detail.operational
                message = "✓ " + t("Member status updated.")
            } catch (e: ResponseException) {
                message = reasonOf(e, t("That did not work. Try again."))
            } catch (e: IOException) {
                message = t("Connect to the internet to update this member.")
            }
            busy = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { BackLink(onBack) }
        val m = member
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Registration"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = D3Navy)
                Text(m?.let { "${it.firstName} ${it.lastName}".trim() } ?: reference, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = D3Ink)
                DashMuted(listOfNotNull(reference, m?.role?.title, m?.submittedAt?.take(10)?.let { t("Submitted") + " $it" }).joinToString(" · "))
            }
        }
        message?.let { item { DashNote(it) } }
        if (m == null) {
            if (loading) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else {
            item {
                DashPanel(t("Status")) {
                    DashBadge(statusWord(m.status), if (m.status == "APPROVED") DashTone.OK else if (m.status == "REJECTED") DashTone.WARN else DashTone.PLAIN)
                    m.approver?.let { DashMuted(t("Approved by") + ": $it") }
                    m.decisionNote?.takeIf { it.isNotBlank() }?.let { DashMuted(t("Note") + ": $it") }
                }
            }
            if (m.status == "APPROVED" && canManageMembers) {
                item {
                    val operational = operationalStatus ?: m.operational ?: "ACTIVE"
                    DashPanel(t("Association membership")) {
                        DashBadge(
                            statusWord(operational),
                            if (operational == "ACTIVE") DashTone.OK else if (operational == "SUSPENDED") DashTone.WARN else DashTone.PLAIN,
                        )
                        if (operationalTarget == null) {
                            when (operational) {
                                "ACTIVE" -> ActionButton(t("Suspend member"), primary = false, enabled = !busy) {
                                    operationalTarget = "SUSPENDED"
                                }
                                "SUSPENDED" -> ActionButton(t("Reactivate member"), primary = true, enabled = !busy) {
                                    operationalTarget = "ACTIVE"
                                }
                            }
                            if (operational != "REMOVED") {
                                ActionButton(t("Remove member"), primary = false, enabled = !busy) {
                                    operationalTarget = "REMOVED"
                                }
                            }
                        } else {
                            val target = operationalTarget!!
                            Text(
                                when (target) {
                                    "SUSPENDED" -> t("Give a reason for suspending this member.")
                                    "REMOVED" -> t("Remove this member from the association?")
                                    else -> t("Reactivate this member?")
                                },
                                fontSize = 13.sp,
                                color = D3Ink,
                            )
                            if (target == "SUSPENDED") {
                                Field(operationalReason, t("Reason")) { operationalReason = it }
                            }
                            ActionButton(
                                if (busy) t("Saving…") else t("Confirm"),
                                primary = true,
                                enabled = !busy && (target != "SUSPENDED" || operationalReason.isNotBlank()),
                            ) { changeOperational(target) }
                            ActionButton(t("Cancel"), primary = false, enabled = !busy) {
                                operationalTarget = null
                                operationalReason = ""
                            }
                        }
                    }
                }
            }
            item {
                DashPanel(t("About")) {
                    Fact(t("Phone"), m.phone)
                    Fact(t("Email"), m.person?.email)
                    Fact(t("Category"), m.category)
                    Fact(t("Association"), m.association?.name ?: m.associationName)
                    Fact(t("Member ID"), m.memberId)
                    Fact(t("District"), m.district)
                    Fact(t("RDB registration"), if (m.rdbRegistered) "${t("Yes")} · TIN ${m.tin.orEmpty()}" else t("No"))
                }
            }
            item {
                DashPanel(t("Farms"), "${m.sites}") {
                    if (m.siteDetails.isEmpty()) DashMuted(t("No farm details."))
                    m.siteDetails.forEach { s ->
                        Column(
                            Modifier.fillMaxWidth().border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(s.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                            DashMuted(listOfNotNull(s.location?.village, s.location?.district, statusWord(s.status)).filter { it.isNotBlank() }.joinToString(" · "))
                            s.answers.take(4).forEach { a -> DashMuted("${a.label}: ${a.value}") }
                        }
                    }
                }
            }
            if (m.status == "SUBMITTED" && canDecide) {
                item {
                    DashPanel(t("Decision")) {
                        if (!rejecting) {
                            ActionButton(if (busy) t("Saving…") else t("Approve"), primary = true, enabled = !busy) { decide(true) }
                            ActionButton(t("Reject"), primary = false, enabled = !busy) { rejecting = true }
                        } else {
                            Text(t("Why is it rejected? The person is told."), fontSize = 13.sp, color = D3Ink)
                            Field(note, t("e.g. The farm is not in our area.")) { note = it }
                            ActionButton(if (busy) t("Saving…") else t("Reject registration"), primary = true, enabled = !busy && note.trim().length >= 3) { decide(false) }
                            ActionButton(t("Cancel"), primary = false, enabled = !busy) { rejecting = false }
                        }
                    }
                }
            } else if (m.status == "SUBMITTED" && !decidedElsewhere) {
                item { DashMuted(t("Your access is view only: you cannot decide registrations.")) }
            }
            // The association's sections (AssociationMemberExtras.kt): farms added later, vets, activation link, records.
            item {
                AssociationMemberExtras(
                    api = api,
                    reference = reference,
                    version = refresh,
                    canDecide = canDecide,
                    canManageMembers = canManageMembers,
                    onSessionEnded = onSessionEnded,
                    onChanged = { refresh++; onDecided() },
                )
            }
        }
    }
}

// ---------- invitations (the web's Invitations page) ----------

/**
 * The invitations: who was invited, as what, and whether they accepted, with Resend and Revoke, and the
 * "Invite an administrator" form. A system administrator chooses the role and the association; an association
 * administrator invites colleagues for their own association.
 */
@Composable
fun InvitationsScreen(
    api: MworoziHttpApi,
    me: AuthMeDto,
    associations: List<AdminAssociationRowDto>,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val system = me.adminRole == "SYSTEM_ADMIN"
    var list by remember { mutableStateOf<List<InvitationDto>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var inviting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("ASSOCIATION_ADMIN") }
    var association by remember { mutableStateOf(me.association?.code.orEmpty()) }
    var viewer by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        try {
            list = api.invitations()
        } catch (e: ResponseException) {
            message = reasonOf(e, t("The invitations could not be loaded."))
        } catch (e: IOException) {
            message = t("Connect to the internet to see the invitations.")
        }
    }

    fun act(label: String, call: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                call()
                message = "✓ $label"
                refresh++
            } catch (e: ResponseException) {
                message = reasonOf(e, t("That did not work. Try again."))
            } catch (e: IOException) {
                message = t("Connect to the internet first.")
            }
            busy = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { BackLink(onBack) }
        item { Text(t("Invitations"), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = D3Ink) }
        message?.let { item { DashNote(it) } }
        item {
            if (!inviting) {
                ActionButton(t("Invite administrator"), primary = true, enabled = true) { inviting = true }
            } else {
                DashPanel(t("Invite an administrator"), t("They get an email to choose their password.")) {
                    Field(first, t("First name")) { first = it }
                    Field(last, t("Last name")) { last = it }
                    Field(email, t("Email"), KeyboardType.Email) { email = it.trim() }
                    Field(phone, t("Phone number"), KeyboardType.Phone) { phone = it.filter { c -> c.isDigit() }.take(10) }
                    if (system) {
                        Text(t("Role"), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                        listOf("ASSOCIATION_ADMIN" to t("Association administrator"), "SYSTEM_ADMIN" to t("System administrator")).forEach { (code, label) ->
                            Choice(label, role == code) { role = code }
                        }
                        if (role == "ASSOCIATION_ADMIN") {
                            Text(t("Association"), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = D3Ink)
                            associations.forEach { a -> Choice(a.name, association == a.code) { association = a.code } }
                        }
                    }
                    Choice(t("View only"), viewer) { viewer = !viewer }
                    ActionButton(if (busy) t("Sending…") else t("Send invitation"), primary = true, enabled = !busy && first.isNotBlank() && last.isNotBlank() && email.contains('@')) {
                        act(t("Invitation sent to") + " $email") {
                            api.invite(buildJsonObject {
                                put("firstName", first.trim())
                                put("lastName", last.trim())
                                put("email", email)
                                if (phone.isNotBlank()) put("phone", phone)
                                put("role", if (system) role else "ASSOCIATION_ADMIN")
                                if (!system || role == "ASSOCIATION_ADMIN") put("association", association)
                                put("access", if (viewer) "VIEWER" else "ADMIN")
                            })
                            inviting = false
                            first = ""; last = ""; email = ""; phone = ""
                        }
                    }
                    ActionButton(t("Cancel"), primary = false, enabled = !busy) { inviting = false }
                }
            }
        }
        val rows = list
        if (rows == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else {
            if (rows.isEmpty()) item { DashMuted(t("No invitation yet.")) }
            rows.forEach { inv ->
                item {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).border(BorderStroke(1.dp, D3Line), RoundedCornerShape(10.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${inv.firstName} ${inv.lastName}".trim().ifBlank { inv.email.orEmpty() }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
                            inv.status?.let { DashBadge(statusWord(it), if (it == "ACCEPTED") DashTone.OK else if (it == "PENDING") DashTone.PLAIN else DashTone.WARN) }
                        }
                        DashMuted(listOfNotNull(inv.email, roleWord(inv.role), inv.association?.name, inv.expiresAt?.take(10)?.let { t("expires") + " $it" }).joinToString(" · "))
                        if (inv.status == "PENDING" || inv.status == "EXPIRED") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DashLink(t("Resend")) { act(t("Invitation sent again")) { api.resendInvitation(inv.id) } }
                                DashLink(t("Revoke")) { act(t("Invitation revoked")) { api.revokeInvitation(inv.id) } }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- administrators (the web's Administrators page, system administrators) ----------

@Composable
fun AdministratorsScreen(api: MworoziHttpApi, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<AdministratorDto>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh) {
        try {
            list = api.administrators()
        } catch (e: ResponseException) {
            message = reasonOf(e, t("The administrators could not be loaded."))
        } catch (e: IOException) {
            message = t("Connect to the internet to see the administrators.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { BackLink(onBack) }
        item { Text(t("Administrators"), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = D3Ink) }
        message?.let { item { DashNote(it) } }
        val rows = list
        if (rows == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = D3Navy) } }
        } else {
            rows.forEach { a ->
                item {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).border(BorderStroke(1.dp, D3Line), RoundedCornerShape(10.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${a.firstName} ${a.lastName}".trim(), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Ink, modifier = Modifier.weight(1f))
                            a.status?.let { DashBadge(statusWord(it), if (it == "ACTIVE") DashTone.OK else DashTone.WARN) }
                        }
                        DashMuted(listOfNotNull(a.email, a.lastSignInAt?.take(10)?.let { t("last sign-in") + " $it" } ?: t("never signed in")).joinToString(" · "))
                        a.roles.forEach { r -> DashMuted(listOfNotNull(roleWord(r.adminRole), r.association?.name).joinToString(" · ")) }
                        val label = if (a.status == "SUSPENDED") t("Reactivate") else t("Suspend")
                        DashLink(label) {
                            scope.launch {
                                try {
                                    if (a.status == "SUSPENDED") api.reactivateAdministrator(a.id) else api.suspendAdministrator(a.id)
                                    message = "✓ " + "${a.firstName} ${a.lastName}".trim() + " · " + label
                                    refresh++
                                } catch (e: ResponseException) {
                                    message = reasonOf(e, t("That did not work. Try again."))
                                } catch (e: IOException) {
                                    message = t("Connect to the internet first.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- parts ----------

@Composable
private fun BackLink(onBack: () -> Unit) {
    TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Text("← " + t("Back"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = D3Navy)
    }
}

@Composable
private fun Fact(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = D3Muted, modifier = Modifier.weight(0.4f))
        Text(value, fontSize = 13.sp, color = D3Ink, modifier = Modifier.weight(0.6f))
    }
}

@Composable
private fun ActionButton(text: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (primary) (if (enabled) D3Navy else D3Navy.copy(alpha = 0.4f)) else Color.White)
            .let { if (primary) it else it.border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)) }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (primary) Color.White else D3Ink) }
}

@Composable
private fun Field(value: String, placeholder: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(8.dp)).border(BorderStroke(1.dp, D3Line), RoundedCornerShape(8.dp)).background(Color.White).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) androidx.compose.material3.Text(placeholder, fontSize = 14.sp, color = Color(0xFFA1A1AA))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            textStyle = TextStyle(fontSize = 14.sp, color = D3Ink),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(BorderStroke(if (on) 2.dp else 1.dp, if (on) D3Navy else D3Line), RoundedCornerShape(8.dp))
            .background(if (on) D3Navy.copy(alpha = 0.05f) else Color.White).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (on) "◉  " else "○  ", fontSize = 14.sp, color = D3Navy)
        Text(label, fontSize = 14.sp, color = D3Ink)
    }
}

private fun statusWord(s: String): String = s.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

private fun roleWord(role: String?): String? = when (role) {
    "SYSTEM_ADMIN" -> t("System administrator")
    "NATIONAL_ADMIN" -> t("National administrator")
    "ASSOCIATION_ADMIN" -> t("Association administrator")
    else -> role
}
