package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.MyNotificationDto
import rw.mworozi.mobile.net.MyNotificationsDto

private val NoticeInk = Color(0xFF09090B)
private val NoticeMuted = Color(0xFF71717A)

@Composable
internal fun MyNotificationsPage(api: MworoziHttpApi, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<MyNotificationsDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                data = api.myNotifications()
            } catch (e: ResponseException) {
                error = "Could not load notifications (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                error = "The server returned notification data the app could not read."
            } finally {
                loading = false
            }
        }
    }

    fun perform(id: String?, action: suspend () -> Unit) {
        scope.launch {
            busyId = id ?: "all"
            error = null
            message = null
            try {
                action()
                data = api.myNotifications()
                message = if (id == null) "All notifications marked as read." else "Notification marked as read."
            } catch (e: ResponseException) {
                error = "Could not update notifications (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                error = "The server returned notification data the app could not read."
            } finally {
                busyId = null
            }
        }
    }

    LaunchedEffect(api) { refresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onBack) { Text("Back") }
                TextButton(onClick = { refresh() }, enabled = !loading) { Text("Refresh") }
            }
            Text("Notifications", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = NoticeInk)
            data?.let {
                Text("${it.unread} unread · ${it.archived} archived", fontSize = 14.sp, color = NoticeMuted)
            }
        }
        data?.takeIf { it.unread > 0 }?.let {
            item {
                Button(
                    onClick = { perform(null) { api.markAllNotificationsRead() } },
                    enabled = busyId == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (busyId == "all") CircularProgressIndicator()
                    else Text("Mark all as read")
                }
            }
        }
        message?.let { item { Text(it, color = Color(0xFF087443), fontSize = 14.sp) } }
        error?.let { item { Text(it, color = Color(0xFFB91C1C), fontSize = 14.sp) } }
        if (loading && data == null) {
            item { CircularProgressIndicator() }
        } else if (data?.items.isNullOrEmpty() && error == null) {
            item { Text("You have no notifications.", color = NoticeMuted) }
        }
        items(data?.items.orEmpty(), key = { it.id }) { notification ->
            NotificationCard(
                notification = notification,
                busy = busyId == notification.id,
                onMarkRead = { perform(notification.id) { api.markNotificationRead(notification.id) } },
            )
        }
    }
}

@Composable
private fun NotificationCard(
    notification: MyNotificationDto,
    busy: Boolean,
    onMarkRead: () -> Unit,
) {
    Card(shape = RoundedCornerShape(10.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(notification.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = NoticeInk)
            Text(notification.body, fontSize = 14.sp, color = NoticeMuted)
            Text(
                "${notification.category.replace('_', ' ')} · ${notification.createdAt}",
                fontSize = 12.sp,
                color = NoticeMuted,
            )
            if (!notification.read) {
                TextButton(onClick = onMarkRead, enabled = !busy) {
                    if (busy) CircularProgressIndicator()
                    else Text("Mark as read")
                }
            }
        }
    }
}
