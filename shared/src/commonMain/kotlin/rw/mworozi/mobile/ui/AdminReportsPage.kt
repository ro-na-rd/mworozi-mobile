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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import rw.mworozi.mobile.net.AdminReportRunDto
import rw.mworozi.mobile.net.GenerateAdminReportDto
import rw.mworozi.mobile.net.MworoziHttpApi

private val ReportInk = Color(0xFF09090B)
private val ReportMuted = Color(0xFF71717A)

@Composable
internal fun AdminReportsPage(api: MworoziHttpApi, canManage: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var runs by remember { mutableStateOf<List<AdminReportRunDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var generating by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf("") }
    var period by remember { mutableStateOf("") }
    var tellPeople by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                runs = api.adminReportRuns()
            } catch (e: ResponseException) {
                error = "Could not load report runs (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and try again."
            } catch (e: SerializationException) {
                error = "The server returned report data the app could not read."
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
            Text("Reports & analytics", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = ReportInk)
            Text("Review report runs or generate a report for a period.", fontSize = 14.sp, color = ReportMuted)
        }
        error?.let { item { Text(it, color = Color(0xFFB91C1C), fontSize = 14.sp) } }
        message?.let { item { Text(it, color = Color(0xFF087443), fontSize = 14.sp) } }
        if (canManage) {
            item {
                Card(shape = RoundedCornerShape(10.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Generate a report", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ReportInk)
                        OutlinedTextField(
                            value = type,
                            onValueChange = { type = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Report type (e.g. farm-monthly-poultry)") },
                            singleLine = true,
                            enabled = !generating,
                        )
                        OutlinedTextField(
                            value = period,
                            onValueChange = { period = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Period (YYYY-MM, YYYY-Qn, or YYYY)") },
                            singleLine = true,
                            enabled = !generating,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = tellPeople,
                                onCheckedChange = { tellPeople = it },
                                enabled = !generating,
                            )
                            Text("Notify people concerned", fontSize = 14.sp, color = ReportInk)
                        }
                        Button(
                            onClick = {
                                when {
                                    type.isBlank() -> error = "Enter the report type."
                                    !Regex("^\\d{4}(-\\d{2}|-Q[1-4])?$").matches(period) ->
                                        error = "Enter a year, month (YYYY-MM), or quarter (YYYY-Q1 to YYYY-Q4)."
                                    else -> scope.launch {
                                        generating = true
                                        error = null
                                        message = null
                                        try {
                                            val result = api.generateAdminReport(
                                                GenerateAdminReportDto(type.trim(), period.trim(), tellPeople),
                                            )
                                            message = "${result.type} ${result.period}: ${result.created} created, " +
                                                "${result.revised} revised, ${result.unchanged} unchanged, ${result.locked} locked."
                                            runs = api.adminReportRuns()
                                        } catch (e: ResponseException) {
                                            error = "Could not generate the report (HTTP ${e.response.status.value}). Check the type and period."
                                        } catch (e: IOException) {
                                            error = "No connection. Reconnect and try again."
                                        } catch (e: SerializationException) {
                                            error = "The server returned report data the app could not read."
                                        } finally {
                                            generating = false
                                        }
                                    }
                                }
                            },
                            enabled = !generating,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (generating) CircularProgressIndicator()
                            else Text("Generate report")
                        }
                    }
                }
            }
        }
        item { Text("Recent report runs", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ReportInk) }
        if (loading && runs.isEmpty()) {
            item { CircularProgressIndicator() }
        } else if (runs.isEmpty() && error == null) {
            item { Text("No report runs are available.", color = ReportMuted) }
        }
        items(runs, key = { it.id }) { run ->
            Card(shape = RoundedCornerShape(10.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("${run.kind} · ${run.runDay}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ReportInk)
                    run.by?.takeIf(String::isNotBlank)?.let { Text("Started by $it", fontSize = 13.sp, color = ReportMuted) }
                    run.summary.forEach { summary ->
                        Text(
                            "${summary.type} · ${summary.period}: ${summary.created} created, ${summary.revised} revised, " +
                                "${summary.unchanged} unchanged, ${summary.locked} locked",
                            fontSize = 13.sp,
                            color = ReportMuted,
                        )
                    }
                    run.error?.takeIf(String::isNotBlank)?.let { Text(it, fontSize = 13.sp, color = Color(0xFFB91C1C)) }
                }
            }
        }
    }
}
