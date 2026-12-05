package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

// Notifications (GET /me/notifications) for a portal: ADMIN for administrators, FARMER for farmers and businesses.
// The server's default is FARMER, so an administrator's screens must ask for ADMIN.

@Serializable
data class NotificationPreferenceDto(
    /** VACCINATION, PRODUCTION, TRAINING, COOPERATIVE, SECURITY or SYSTEM. */
    val category: String = "",
    val inApp: Boolean = true,
    val sms: Boolean = false,
    val email: Boolean = false,
)

@Serializable
data class NotificationPreferencesDto(val preferences: List<NotificationPreferenceDto> = emptyList())

@Serializable
internal data class NotificationIdsDto(val ids: List<String>)

suspend fun MworoziHttpApi.notifications(portal: String, archived: Boolean = false): MyNotificationsDto =
    http.get(url("me/notifications")) {
        parameter("portal", portal)
        parameter("archived", archived)
    }.body()

suspend fun MworoziHttpApi.markNotificationUnread(id: String) {
    http.post(url("me/notifications/${id.encodeURLPath()}/unread"))
}

suspend fun MworoziHttpApi.markAllNotificationsRead(portal: String) {
    http.post(url("me/notifications/read-all")) { parameter("portal", portal) }
}

suspend fun MworoziHttpApi.archiveNotifications(ids: List<String>) {
    http.post(url("me/notifications/archive")) {
        contentType(ContentType.Application.Json)
        setBody(NotificationIdsDto(ids))
    }
}

suspend fun MworoziHttpApi.restoreNotification(id: String) {
    http.post(url("me/notifications/${id.encodeURLPath()}/restore"))
}

suspend fun MworoziHttpApi.deleteNotifications(ids: List<String>) {
    http.post(url("me/notifications/delete")) {
        contentType(ContentType.Application.Json)
        setBody(NotificationIdsDto(ids))
    }
}

suspend fun MworoziHttpApi.emptyNotificationArchive(portal: String) {
    http.delete(url("me/notifications/archive")) { parameter("portal", portal) }
}

suspend fun MworoziHttpApi.notificationPreferences(): NotificationPreferencesDto =
    http.get(url("me/notifications/preferences")).body()

suspend fun MworoziHttpApi.saveNotificationPreferences(preferences: List<NotificationPreferenceDto>): NotificationPreferencesDto =
    http.put(url("me/notifications/preferences")) {
        contentType(ContentType.Application.Json)
        setBody(NotificationPreferencesDto(preferences))
    }.body()
