package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AccountProfileDto
import rw.mworozi.mobile.net.AccountSecurityDto
import rw.mworozi.mobile.net.AccountSessionDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.account
import rw.mworozi.mobile.net.accountSecurity
import rw.mworozi.mobile.net.accountSessions
import rw.mworozi.mobile.net.changePassword
import rw.mworozi.mobile.net.confirmEmailChange
import rw.mworozi.mobile.net.endAccountSession
import rw.mworozi.mobile.net.setEmailCodes
import rw.mworozi.mobile.net.signOutOtherSessions
import rw.mworozi.mobile.net.startEmailChange
import rw.mworozi.mobile.net.updateAccountName

// My profile for administrators, as the web's account page: who you are, your role, your password, your email,
// sign-in codes by email, and where you are signed in.

private enum class AccountDialog { NAME, PASSWORD, EMAIL, CODES_OFF, OTHERS }

@Composable
internal fun AdminAccountPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val profile = rememberAdminLoad(context, "account.profile", AccountProfileDto.serializer()) { context.api.account() }
    val security = rememberAdminLoad(context, "account.security", AccountSecurityDto.serializer()) { context.api.accountSecurity() }
    val sessions = rememberAdminLoad(context, "account.sessions", ListSerializer(AccountSessionDto.serializer())) {
        context.api.accountSessions()
    }
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun act(success: String, after: () -> Unit = {}, action: suspend () -> Unit) {
        busy = true
        done = null
        error = null
        scope.launch {
            try {
                action()
                done = success
                dialog = null
                after()
            } catch (e: Throwable) {
                error = adminFailureText(e, context)
            } finally {
                busy = false
            }
        }
    }

    val p = profile.state.value
    val s = security.state.value
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("My profile", null) }
        if (profile.state.fromCache) item { SavedNote() }
        if (me.mustChangePassword) {
            item {
                AdminCard {
                    Text("You signed in with a one-time password. Choose your own password to continue.", fontSize = 14.sp, color = Color(0xFFB45309))
                    SecondaryButton("Choose a password") { dialog = AccountDialog.PASSWORD }
                }
            }
        }
        done?.let { item { Text(it, fontSize = 14.sp, color = Color(0xFF15803D)) } }
        error?.let { item { Text(it, fontSize = 14.sp, color = Color(0xFFB91C1C)) } }
        item {
            AdminCard {
                val name = p?.let { "${it.firstName} ${it.lastName}".trim() } ?: "${me.firstName} ${me.lastName}".trim()
                Text(name.ifBlank { "Administrator" }, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AdminInk)
                Text(roleTitle(me.adminRole), fontSize = 14.sp, color = AdminInk)
                (me.association?.name ?: me.organisation?.name)?.let { MutedText(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Edit name", enabled = !busy && p != null) { dialog = AccountDialog.NAME }
                    SecondaryButton("Change password", enabled = !busy) { dialog = AccountDialog.PASSWORD }
                }
            }
        }
        item { SectionTitle("Contact") }
        item {
            AdminCard {
                LabelValue("Email", p?.email ?: s?.email ?: "No email on file")
                LabelValue("Phone", p?.phone.orEmpty().ifBlank { "—" })
                SecondaryButton(if ((p?.email ?: s?.email).isNullOrBlank()) "Add an email" else "Change email", enabled = !busy) {
                    dialog = AccountDialog.EMAIL
                }
                MutedText("To change your phone number, ask a system administrator.")
            }
        }
        item { SectionTitle("Role and access") }
        item {
            AdminCard {
                LabelValue("Role", roleTitle(me.adminRole))
                me.association?.let { LabelValue("Association", it.name) }
                if (me.adminRole == "NATIONAL_ADMIN") LabelValue("Organisation", me.organisation?.name ?: "National level")
                val canDo = if (me.adminRole == "SYSTEM_ADMIN") "Full platform administration" else accessName(me.access)
                if (canDo.isNotBlank()) LabelValue("Can do", canDo)
                val others = me.roles.orEmpty().filter { it.id != me.activeRoleId }
                if (others.isNotEmpty()) {
                    LabelValue(
                        "Other roles",
                        others.joinToString(", ") { it.association?.name ?: it.organisation?.name ?: roleTitle(it.adminRole) },
                    )
                }
            }
        }
        item { SectionTitle("Sign-in codes by email", "A code is emailed to you each time you sign in.") }
        item {
            AdminCard {
                if (s == null) {
                    LoadingOrMessage(security.state)
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (s.emailCodes) "On" else "Off", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                            when {
                                s.authenticatorApp -> MutedText("You use an authenticator app. Manage it on the web.")
                                !s.emailCodesAvailable -> MutedText("The server cannot send emails right now.")
                                s.email.isNullOrBlank() -> MutedText("Add an email first.")
                            }
                        }
                        Switch(
                            checked = s.emailCodes,
                            enabled = !busy && s.emailCodesAvailable && !s.email.isNullOrBlank(),
                            onCheckedChange = { on ->
                                if (on) {
                                    act("Sign-in codes by email are on.", after = { security.refresh() }) { context.api.setEmailCodes(true, null) }
                                } else {
                                    dialog = AccountDialog.CODES_OFF
                                }
                            },
                        )
                    }
                }
            }
        }
        item { SectionTitle("Where you are signed in") }
        val list = sessions.state.value
        if (list == null) {
            item { LoadingOrMessage(sessions.state) }
        } else {
            items(list, key = { it.id }) { session ->
                AdminCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (session.current) "This phone" else "Another phone or browser", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                            MutedText("Signed in ${dayOf(session.createdAt)} · last used ${dayOf(session.lastSeenAt)}")
                        }
                        if (!session.current) {
                            SecondaryButton("Sign out", enabled = !busy) {
                                act("Signed out there.", after = { sessions.refresh() }) { context.api.endAccountSession(session.id) }
                            }
                        }
                    }
                }
            }
            if (list.count { !it.current } > 0) {
                item { SecondaryButton("Sign out everywhere else", enabled = !busy) { dialog = AccountDialog.OTHERS } }
            }
        }
        item {
            RefreshButton(profile.state.loading || security.state.loading || sessions.state.loading) {
                profile.refresh()
                security.refresh()
                sessions.refresh()
            }
        }
    }

    when (dialog) {
        AccountDialog.NAME -> NameDialog(p, busy, onDismiss = { dialog = null }) { first, last ->
            act("Your name is saved.", after = { profile.refresh() }) { context.api.updateAccountName(first, last) }
        }
        AccountDialog.PASSWORD -> PasswordDialog(busy, onDismiss = { dialog = null }) { current, new ->
            act("Your password is changed.") { context.api.changePassword(current, new) }
        }
        AccountDialog.EMAIL -> EmailDialog(context, onDismiss = { dialog = null }) { email ->
            dialog = null
            done = "Your email is now $email."
            profile.refresh()
            security.refresh()
        }
        AccountDialog.CODES_OFF -> SecretDialog(
            title = "Turn off sign-in codes",
            body = "Type your password to turn off the codes sent by email.",
            label = "Password",
            confirm = "Turn off",
            busy = busy,
            onDismiss = { dialog = null },
        ) { password ->
            act("Sign-in codes by email are off.", after = { security.refresh() }) { context.api.setEmailCodes(false, password) }
        }
        AccountDialog.OTHERS -> AlertDialog(
            onDismissRequest = { if (!busy) dialog = null },
            title = { Text("Sign out everywhere else") },
            text = { Text("Every other phone and browser signed in to your account is signed out. This phone stays signed in.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    act("Signed out everywhere else.", after = { sessions.refresh() }) { context.api.signOutOtherSessions() }
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { dialog = null }) { Text("Cancel") } },
        )
        null -> Unit
    }
}

@Composable
private fun NameDialog(profile: AccountProfileDto?, busy: Boolean, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var first by remember { mutableStateOf(profile?.firstName.orEmpty()) }
    var last by remember { mutableStateOf(profile?.lastName.orEmpty()) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Edit name") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = first, onValueChange = { first = it }, label = { Text("First name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = last, onValueChange = { last = it }, label = { Text("Last name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && first.isNotBlank() && last.isNotBlank(), onClick = { onSave(first, last) }) { Text(if (busy) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordDialog(busy: Boolean, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val strong = new.length >= 12 && new.any { it.isLetter() } && new.any { it.isDigit() }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecretField(current, "Current password") { current = it }
                SecretField(new, "New password") { new = it }
                SecretField(confirm, "Confirm new password") { confirm = it }
                MutedText("At least 12 characters, with letters and a number, and not your name.")
                if (confirm.isNotEmpty() && confirm != new) Text("The passwords are not the same.", fontSize = 13.sp, color = Color(0xFFB91C1C))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && current.isNotEmpty() && strong && confirm == new, onClick = { onSave(current, new) }) {
                Text(if (busy) "Saving…" else "Save password")
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Adding or changing the email: the address and the password, then the code sent to it. */
@Composable
private fun EmailDialog(context: AdminContext, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var sentTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val validEmail = "@" in email && "." in email.substringAfter("@")

    fun run(action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (e: Throwable) {
                error = adminFailureText(e, context)
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (sentTo == null) "Change email" else "Enter the code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sentTo == null) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("New email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecretField(password, "Your password") { password = it }
                } else {
                    Text("We sent a code to $sentTo. Type it here.", fontSize = 14.sp)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, fontSize = 13.sp, color = Color(0xFFB91C1C)) }
            }
        },
        confirmButton = {
            if (sentTo == null) {
                TextButton(enabled = !busy && validEmail && password.isNotEmpty(), onClick = {
                    run {
                        val started = context.api.startEmailChange(email, password)
                        if (started.confirmed) onDone(email.trim()) else sentTo = started.sentTo.ifBlank { email.trim() }
                    }
                }) { Text(if (busy) "Sending…" else "Send code") }
            } else {
                TextButton(enabled = !busy && code.isNotBlank(), onClick = {
                    run { onDone(context.api.confirmEmailChange(code).email ?: email.trim()) }
                }) { Text(if (busy) "Checking…" else "Confirm") }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SecretDialog(
    title: String,
    body: String,
    label: String,
    confirm: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body, fontSize = 14.sp)
                SecretField(value, label) { value = it }
            }
        },
        confirmButton = { TextButton(enabled = !busy && value.isNotEmpty(), onClick = { onConfirm(value) }) { Text(confirm) } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SecretField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}
