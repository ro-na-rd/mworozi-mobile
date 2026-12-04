package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import rw.mworozi.mobile.net.AssociationCommunicationDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewAssociationMessageDto

private val CommunicationInk = Color(0xFF09090B)
private val CommunicationMuted = Color(0xFF71717A)

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AssociationCommunicationPage(
    api: MworoziHttpApi,
    canManage: Boolean,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<AssociationCommunicationDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var selectedAudiences by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                data = api.associationCommunication()
            } catch (e: ResponseException) {
                error = "Could not load association communications (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                error = "The server returned communication data the app could not read."
            } finally {
                loading = false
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
            Text("Communication", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = CommunicationInk)
            Text(
                "Send a message to selected association member groups.",
                fontSize = 14.sp,
                color = CommunicationMuted,
            )
        }
        data?.let { current ->
            item {
                Card(shape = RoundedCornerShape(10.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Messages today", fontSize = 13.sp, color = CommunicationMuted)
                        Text("${current.sentToday} / ${current.perDay}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = CommunicationInk)
                    }
                }
            }
        }
        message?.let { item { Text(it, color = Color(0xFF087443), fontSize = 14.sp) } }
        error?.let { item { Text(it, color = Color(0xFFB91C1C), fontSize = 14.sp) } }
        if (canManage) {
            item {
                Card(shape = RoundedCornerShape(10.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("New message", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = CommunicationInk)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Subject") },
                            singleLine = true,
                            enabled = !sending,
                        )
                        OutlinedTextField(
                            value = body,
                            onValueChange = { body = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Message (up to 1,000 characters)") },
                            minLines = 3,
                            maxLines = 6,
                            enabled = !sending,
                        )
                        Text("Recipients", fontSize = 13.sp, color = CommunicationMuted)
                        val audiences = data?.audiences.orEmpty()
                        if (audiences.isEmpty()) {
                            Text("Recipient groups are not available.", fontSize = 13.sp, color = CommunicationMuted)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                audiences.forEach { audience ->
                                    FilterChip(
                                        selected = audience.value in selectedAudiences,
                                        onClick = {
                                            selectedAudiences = if (audience.value in selectedAudiences) {
                                                selectedAudiences - audience.value
                                            } else {
                                                selectedAudiences + audience.value
                                            }
                                        },
                                        label = { Text("${audience.label} (${audience.members})") },
                                        enabled = !sending,
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                when {
                                    title.isBlank() -> error = "Enter a subject."
                                    body.isBlank() -> error = "Enter a message."
                                    body.length > 1000 -> error = "Keep the message to 1,000 characters or fewer."
                                    selectedAudiences.isEmpty() -> error = "Choose at least one recipient group."
                                    else -> scope.launch {
                                        sending = true
                                        error = null
                                        message = null
                                        try {
                                            api.sendAssociationMessage(
                                                NewAssociationMessageDto(
                                                    title = title.trim(),
                                                    body = body.trim(),
                                                    references = selectedAudiences.toList(),
                                                ),
                                            )
                                            message = "Message sent."
                                            title = ""
                                            body = ""
                                            selectedAudiences = emptySet()
                                            data = api.associationCommunication()
                                        } catch (e: ResponseException) {
                                            error = "Could not send this message (HTTP ${e.response.status.value})."
                                        } catch (e: IOException) {
                                            error = "No connection. Reconnect and try again."
                                        } catch (e: SerializationException) {
                                            error = "The server returned communication data the app could not read."
                                        } finally {
                                            sending = false
                                        }
                                    }
                                }
                            },
                            enabled = !sending && data?.audiences?.isNotEmpty() == true,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (sending) CircularProgressIndicator()
                            else Text("Send message")
                        }
                    }
                }
            }
        }
        item { Text("Recent messages", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CommunicationInk) }
        val messages = data?.messages.orEmpty()
        if (loading && data == null) {
            item { CircularProgressIndicator() }
        } else if (messages.isEmpty() && error == null) {
            item { Text("No messages have been sent yet.", color = CommunicationMuted) }
        }
        items(messages) { sent ->
            Card(shape = RoundedCornerShape(10.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        sent["title"]?.toString()?.trim('"') ?: "Message",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CommunicationInk,
                    )
                    Text(
                        sent["body"]?.toString()?.trim('"')
                            ?: sent["message"]?.toString()?.trim('"')
                            ?: sent.toString(),
                        fontSize = 14.sp,
                        color = CommunicationMuted,
                    )
                    sent["sentAt"]?.let {
                        Text(it.toString().trim('"'), fontSize = 12.sp, color = CommunicationMuted)
                    }
                }
            }
        }
    }
}
