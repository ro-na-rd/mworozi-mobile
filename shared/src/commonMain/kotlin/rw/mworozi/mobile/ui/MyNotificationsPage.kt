package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.MyNotificationDto
import rw.mworozi.mobile.net.MyNotificationsDto
import rw.mworozi.mobile.net.NotificationPreferenceDto
import rw.mworozi.mobile.net.NotificationPreferencesDto
import rw.mworozi.mobile.net.archiveNotifications
import rw.mworozi.mobile.net.deleteNotifications
import rw.mworozi.mobile.net.emptyNotificationArchive
import rw.mworozi.mobile.net.markAllNotificationsRead
import rw.mworozi.mobile.net.markNotificationUnread
import rw.mworozi.mobile.net.notificationPreferences
import rw.mworozi.mobile.net.notifications
import rw.mworozi.mobile.net.restoreNotification
import rw.mworozi.mobile.net.saveNotificationPreferences

// Notifications, as the web's: the inbox and the archive (kept 30 days), read or unread, archive, restore and delete,
// and how each category is received. [portal] is ADMIN for administrators (the server's default is FARMER).

private enum class NoticeView { INBOX, ARCHIVE, SETTINGS }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MyNotificationsPage(context: AdminContext, portal: String = "ADMIN", onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf(NoticeView.INBOX) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val archived = view == NoticeView.ARCHIVE
    val load = rememberAdminLoad(context, "notices.$portal.$archived", MyNotificationsDto.serializer()) {
        context.api.notifications(portal, archived)
    }

    fun act(action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
                load.refresh()
            } catch (e: Throwable) {
                error = adminFailureText(e, context)
            } finally {
                busy = false
            }
        }
    }

    if (view == NoticeView.SETTINGS) {
        NotificationSettings(context, onBack = { view = NoticeView.INBOX })
        return
    }

    val state = load.state
    val data = state.value
    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Notifications", data?.let { "${it.unread} unread · ${it.archived} archived" }) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NoticeChip("Inbox", view == NoticeView.INBOX) { view = NoticeView.INBOX }
                NoticeChip("Archive", view == NoticeView.ARCHIVE) { view = NoticeView.ARCHIVE }
                NoticeChip("How I receive them", false) { view = NoticeView.SETTINGS }
            }
        }
        if (state.fromCache) item { SavedNote() }
        error?.let { item { Text(it, fontSize = 14.sp, color = Color(0xFFB91C1C)) } }
        if (data == null) {
            item { LoadingOrMessage(state) }
        } else {
            if (!archived && data.unread > 0) {
                item { SecondaryButton("Mark all as read", enabled = !busy) { act { context.api.markAllNotificationsRead(portal) } } }
            }
            if (archived && data.items.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MutedText("Archived notifications are deleted after 30 days.")
                        SecondaryButton("Empty the archive", enabled = !busy) { confirmEmpty = true }
                    }
                }
            }
            if (data.items.isEmpty()) {
                item { MutedText(if (archived) "The archive is empty." else "You have no notifications.") }
            }
            items(data.items, key = { it.id }) { notice ->
                NoticeCard(
                    notice = notice,
                    archived = archived,
                    busy = busy,
                    onRead = { act { context.api.markNotificationRead(notice.id) } },
                    onUnread = { act { context.api.markNotificationUnread(notice.id) } },
                    onArchive = { act { context.api.archiveNotifications(listOf(notice.id)) } },
                    onRestore = { act { context.api.restoreNotification(notice.id) } },
                    onDelete = { act { context.api.deleteNotifications(listOf(notice.id)) } },
                )
            }
        }
        item { RefreshButton(state.loading) { load.refresh() } }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the archive") },
            text = { Text("Every archived notification is deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    confirmEmpty = false
                    act { context.api.emptyNotificationArchive(portal) }
                }) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NoticeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
            selectedLabelColor = AdminBlue,
            labelColor = AdminInk,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoticeCard(
    notice: MyNotificationDto,
    archived: Boolean,
    busy: Boolean,
    onRead: () -> Unit,
    onUnread: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    AdminCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                notice.title,
                fontSize = 15.sp,
                fontWeight = if (notice.read) FontWeight.Medium else FontWeight.Bold,
                color = AdminInk,
                modifier = Modifier.weight(1f),
            )
            if (!notice.read && !archived) StatusChip("New", ChipKind.WAIT)
        }
        if (notice.body.isNotBlank()) Text(notice.body, fontSize = 14.sp, color = AdminInk)
        MutedText(listOf(categoryName(notice.category), dayOf(notice.createdAt)).filter { it.isNotBlank() }.joinToString(" · "))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (archived) {
                TextButton(enabled = !busy, onClick = onRestore) { Text("Restore") }
                TextButton(enabled = !busy, onClick = onDelete) { Text("Delete", color = Color(0xFFB91C1C)) }
            } else {
                if (notice.read) {
                    TextButton(enabled = !busy, onClick = onUnread) { Text("Mark unread") }
                } else {
                    TextButton(enabled = !busy, onClick = onRead) { Text("Mark as read") }
                }
                TextButton(enabled = !busy, onClick = onArchive) { Text("Archive") }
            }
        }
    }
}

/** How each category is received: in the app, by email, and by SMS (saved now, sent once SMS is connected). */
@Composable
private fun NotificationSettings(context: AdminContext, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val load = rememberAdminLoad(context, "notices.preferences", NotificationPreferencesDto.serializer()) {
        context.api.notificationPreferences()
    }
    val edited = remember { mutableStateListOf<NotificationPreferenceDto>() }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val loaded = load.state.value?.preferences
    LaunchedEffect(loaded) {
        if (loaded != null && edited.isEmpty()) edited.addAll(loaded)
    }

    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("How I receive notifications", "For each kind of notification. SMS is saved and sent once it is connected.") }
        if (load.state.fromCache) item { SavedNote() }
        done?.let { item { Text(it, fontSize = 14.sp, color = Color(0xFF15803D)) } }
        error?.let { item { Text(it, fontSize = 14.sp, color = Color(0xFFB91C1C)) } }
        if (loaded == null) {
            item { LoadingOrMessage(load.state) }
        } else {
            items(edited.size) { index ->
                val pref = edited[index]
                AdminCard {
                    Text(categoryName(pref.category), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PreferenceBox("In the app", pref.inApp) { edited[index] = pref.copy(inApp = it) }
                        PreferenceBox("Email", pref.email) { edited[index] = pref.copy(email = it) }
                        PreferenceBox("SMS", pref.sms) { edited[index] = pref.copy(sms = it) }
                    }
                }
            }
            item {
                SecondaryButton(if (busy) "Saving…" else "Save", enabled = !busy && edited.toList() != loaded) {
                    busy = true
                    done = null
                    error = null
                    scope.launch {
                        try {
                            val saved = context.api.saveNotificationPreferences(edited.toList())
                            edited.clear()
                            edited.addAll(saved.preferences)
                            load.refresh()
                            done = "Saved."
                        } catch (e: Throwable) {
                            error = adminFailureText(e, context)
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferenceBox(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 13.sp, color = AdminInk)
    }
}

private fun categoryName(category: String): String = when (category.uppercase()) {
    "VACCINATION" -> "Vaccination"
    "PRODUCTION" -> "Production"
    "TRAINING" -> "Training"
    "COOPERATIVE" -> "Cooperative"
    "SECURITY" -> "Security"
    "SYSTEM" -> "System"
    else -> category.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}
