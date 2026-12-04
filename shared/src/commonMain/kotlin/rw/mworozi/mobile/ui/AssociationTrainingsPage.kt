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
import rw.mworozi.mobile.net.AssociationTrainingDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewAssociationTrainingDto

private val TrainingInk = Color(0xFF09090B)
private val TrainingMuted = Color(0xFF71717A)

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AssociationTrainingsPage(
    api: MworoziHttpApi,
    canManage: Boolean,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var trainings by remember { mutableStateOf<List<AssociationTrainingDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var heldOn by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var capacity by remember { mutableStateOf("") }
    var valueChain by remember { mutableStateOf("piggery") }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                trainings = api.associationTrainings()
            } catch (e: ResponseException) {
                error = "Could not load trainings (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                error = "The server returned training data the app could not read."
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
            Text("Extension & trainings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TrainingInk)
            Text("Schedule and review association member training sessions.", fontSize = 14.sp, color = TrainingMuted)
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
                        Text("Schedule a training", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TrainingInk)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Training title") },
                            singleLine = true,
                            enabled = !saving,
                        )
                        OutlinedTextField(
                            value = topic,
                            onValueChange = { topic = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Topic") },
                            singleLine = true,
                            enabled = !saving,
                        )
                        Text("Value chain", fontSize = 13.sp, color = TrainingMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("poultry", "piggery", "apiculture").forEach { chain ->
                                FilterChip(
                                    selected = valueChain == chain,
                                    onClick = { valueChain = chain },
                                    label = { Text(chain.replaceFirstChar { it.uppercase() }) },
                                    enabled = !saving,
                                )
                            }
                        }
                        OutlinedTextField(
                            value = heldOn,
                            onValueChange = { heldOn = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Date (YYYY-MM-DD)") },
                            singleLine = true,
                            enabled = !saving,
                        )
                        OutlinedTextField(
                            value = place,
                            onValueChange = { place = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Place") },
                            singleLine = true,
                            enabled = !saving,
                        )
                        OutlinedTextField(
                            value = capacity,
                            onValueChange = { capacity = it.filter(Char::isDigit) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Capacity (optional)") },
                            singleLine = true,
                            enabled = !saving,
                        )
                        Button(
                            onClick = {
                                val parsedCapacity = capacity.takeIf(String::isNotBlank)?.toIntOrNull()
                                when {
                                    title.isBlank() || topic.isBlank() || place.isBlank() ->
                                        error = "Enter the title, topic and place."
                                    !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(heldOn) ->
                                        error = "Enter the training date as YYYY-MM-DD."
                                    capacity.isNotBlank() && (parsedCapacity == null || parsedCapacity < 1) ->
                                        error = "Capacity must be a positive whole number."
                                    else -> scope.launch {
                                        saving = true
                                        error = null
                                        message = null
                                        try {
                                            val created = api.scheduleAssociationTraining(
                                                NewAssociationTrainingDto(
                                                    title = title.trim(),
                                                    valueChain = valueChain,
                                                    topic = topic.trim(),
                                                    heldOn = heldOn.trim(),
                                                    place = place.trim(),
                                                    capacity = parsedCapacity,
                                                ),
                                            )
                                            message = "Training scheduled: ${created.title}."
                                            title = ""
                                            topic = ""
                                            heldOn = ""
                                            place = ""
                                            capacity = ""
                                            trainings = api.associationTrainings()
                                        } catch (e: ResponseException) {
                                            error = "Could not schedule training (HTTP ${e.response.status.value})."
                                        } catch (e: IOException) {
                                            error = "No connection. Reconnect and try again."
                                        } catch (e: SerializationException) {
                                            error = "The server returned training data the app could not read."
                                        } finally {
                                            saving = false
                                        }
                                    }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (saving) CircularProgressIndicator()
                            else Text("Schedule training")
                        }
                    }
                }
            }
        }
        item { Text("Scheduled trainings", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = TrainingInk) }
        if (loading && trainings.isEmpty()) {
            item { CircularProgressIndicator() }
        } else if (trainings.isEmpty() && error == null) {
            item { Text("No trainings are scheduled yet.", color = TrainingMuted) }
        }
        items(trainings, key = { it.id }) { training ->
            Card(shape = RoundedCornerShape(10.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(training.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TrainingInk)
                    Text("${training.valueChain.replaceFirstChar { it.uppercase() }} · ${training.topic}", color = TrainingMuted)
                    Text("${training.heldOn} · ${training.place}", color = TrainingMuted)
                    Text(
                        if (training.capacity == null) "${training.registered} registered"
                        else "${training.registered} / ${training.capacity} registered",
                        color = TrainingMuted,
                    )
                }
            }
        }
    }
}
