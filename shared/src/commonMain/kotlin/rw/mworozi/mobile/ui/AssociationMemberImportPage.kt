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
import androidx.compose.material3.OutlinedButton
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
import rw.mworozi.mobile.net.AssociationImportCheckDto
import rw.mworozi.mobile.net.AssociationRecentImportDto
import rw.mworozi.mobile.net.ImportResultDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.platform.ExcelFilePickerButton
import rw.mworozi.mobile.platform.PickedExcelFile
import rw.mworozi.mobile.platform.SaveExcelFileButton

private val ImportInk = Color(0xFF09090B)
private val ImportMuted = Color(0xFF71717A)
private val ImportBlue = Color(0xFF0789CF)

@Composable
internal fun AssociationMemberImportPage(
    api: MworoziHttpApi,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<PickedExcelFile?>(null) }
    var checked by remember { mutableStateOf<AssociationImportCheckDto?>(null) }
    var imported by remember { mutableStateOf<ImportResultDto?>(null) }
    var recent by remember { mutableStateOf<List<AssociationRecentImportDto>>(emptyList()) }
    var consent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var recentLoading by remember { mutableStateOf(true) }
    var recentRefresh by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var recentError by remember { mutableStateOf<String?>(null) }
    var templateBytes by remember { mutableStateOf<ByteArray?>(null) }
    var templateLoading by remember { mutableStateOf(false) }
    var templateMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(recentRefresh) {
        recentLoading = true
        recentError = null
        try {
            recent = api.recentAssociationMemberImports()
        } catch (e: ResponseException) {
            recentError = "Recent imports could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            recentError = "Connect to the internet to load recent imports."
        } catch (e: SerializationException) {
            recentError = "The server returned recent-import data the app could not read."
        } finally {
            recentLoading = false
        }
    }

    fun checkWorkbook() {
        val selected = file ?: return
        scope.launch {
            busy = true
            checked = null
            imported = null
            error = null
            try {
                checked = api.associationMemberImportCheck(selected.fileName, selected.bytes)
            } catch (e: ResponseException) {
                error = "The workbook could not be checked (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Reconnect and check the workbook again."
            } catch (e: SerializationException) {
                error = "The server returned workbook-check data the app could not read."
            } finally {
                busy = false
            }
        }
    }

    fun importReadyRows() {
        val selected = file ?: return
        if (!consent || checked?.ready == 0) return
        scope.launch {
            busy = true
            error = null
            try {
                imported = api.importAssociationMembers(selected.fileName, selected.bytes, consent = true)
                file = null
                checked = null
                consent = false
                recentRefresh++
            } catch (e: ResponseException) {
                error = "The ready rows could not be imported (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "No connection. Check recent imports before retrying; the server may have received the file."
                recentRefresh++
            } catch (e: SerializationException) {
                error = "The import response could not be read. Check recent imports before retrying."
                recentRefresh++
            } finally {
                busy = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack) { Text("Back", color = ImportBlue) }
            Text("Import members", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = ImportInk)
            Text(
                "Check a completed Excel template before adding its ready rows to this association.",
                fontSize = 14.sp,
                color = ImportMuted,
            )
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("1. Get the template", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ImportInk)
                    Text(
                        "Download the association's Excel template, fill in member details, then choose the saved .xlsx file.",
                        fontSize = 13.sp,
                        color = ImportMuted,
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                templateLoading = true
                                templateMessage = null
                                error = null
                                templateBytes = null
                                try {
                                    val downloaded = api.associationMemberImportTemplate()
                                    if (downloaded.isEmpty()) {
                                        error = "The server returned an empty Excel template."
                                    } else {
                                        templateBytes = downloaded
                                    }
                                } catch (e: ResponseException) {
                                    error = "The Excel template could not be downloaded (HTTP ${e.response.status.value})."
                                } catch (e: IOException) {
                                    error = "No connection. Reconnect and download the template again."
                                } catch (e: SerializationException) {
                                    error = "The server returned a template the app could not read."
                                } finally {
                                    templateLoading = false
                                }
                            }
                        },
                        enabled = !templateLoading && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (templateLoading) CircularProgressIndicator()
                        else Text("Download Excel template", color = ImportBlue)
                    }
                    templateBytes?.let { bytes ->
                        SaveExcelFileButton(
                            label = "Save members-template.xlsx",
                            enabled = !busy,
                            fileName = "members-template.xlsx",
                            bytes = bytes,
                            onSaved = { templateMessage = "Template ready to fill in." },
                            onError = { templateMessage = it },
                        )
                    }
                    templateMessage?.let { Text(it, fontSize = 13.sp, color = ImportMuted) }
                    ExcelFilePickerButton(
                        label = file?.fileName ?: "Choose completed Excel workbook",
                        enabled = !busy,
                        onPicked = { selected ->
                            file = null
                            checked = null
                            imported = null
                            consent = false
                            if (!selected.fileName.endsWith(".xlsx", ignoreCase = true)) {
                                error = "Choose an .xlsx workbook downloaded from this page."
                            } else if (selected.bytes.size > 5 * 1024 * 1024) {
                                error = "The workbook is larger than the 5 MB upload limit."
                            } else {
                                file = selected
                                checked = null
                                imported = null
                                consent = false
                                error = null
                            }
                        },
                        onError = { error = it },
                    )
                }
            }
        }
        error?.let { message ->
            item {
                Text(message, fontSize = 14.sp, color = Color(0xFFB91C1C))
            }
        }
        item {
            Button(
                onClick = ::checkWorkbook,
                enabled = file != null && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy && checked == null && imported == null) CircularProgressIndicator()
                else Text("Check workbook")
            }
        }
        checked?.let { result ->
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("2. Review the check", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ImportInk)
                        Text(
                            "${result.ready} ready · ${result.errors} errors · ${result.duplicates} duplicates · ${result.rows} rows",
                            fontSize = 14.sp,
                            color = ImportInk,
                        )
                        result.issues.take(10).forEach { issue ->
                            Text(
                                "Row ${issue.row}: ${issue.message.orEmpty().ifBlank { issue.check }}",
                                fontSize = 13.sp,
                                color = if (issue.check == "ERROR") Color(0xFFB91C1C) else ImportMuted,
                            )
                        }
                        if (result.issues.size > 10) {
                            Text("${result.issues.size - 10} more rows need attention.", fontSize = 13.sp, color = ImportMuted)
                        }
                        if (result.preview.isNotEmpty()) {
                            Text("Preview", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ImportInk)
                            result.preview.take(5).forEach { row ->
                                Text(
                                    "Row ${row.row} · ${row.name.orEmpty()} · ${row.actorType.orEmpty()} · ${row.check}",
                                    fontSize = 12.sp,
                                    color = ImportMuted,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = consent, onCheckedChange = { consent = it }, enabled = !busy)
                            Text(
                                "I confirm these people agreed to be registered by the association.",
                                modifier = Modifier.weight(1f),
                                fontSize = 13.sp,
                                color = ImportInk,
                            )
                        }
                        Button(
                            onClick = ::importReadyRows,
                            enabled = !busy && consent && result.ready > 0,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (busy) "Importing…" else "Import ready rows")
                        }
                    }
                }
            }
        }
        imported?.let { result ->
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Import complete", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ImportInk)
                        Text(
                            "${result.added} members added · ${result.leftOut} left out · ${result.errors} errors · ${result.duplicates} duplicates",
                            fontSize = 14.sp,
                            color = ImportInk,
                        )
                        Text(
                            "Activation links are sent by the server to the new members.",
                            fontSize = 13.sp,
                            color = ImportMuted,
                        )
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recent imports", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ImportInk)
                TextButton(onClick = { recentRefresh++ }, enabled = !recentLoading) { Text("Refresh") }
            }
        }
        if (recentLoading && recent.isEmpty()) {
            item { CircularProgressIndicator() }
        } else if (recent.isEmpty() && recentError == null) {
            item { Text("No imports in the last 90 days.", fontSize = 13.sp, color = ImportMuted) }
        }
        recentError?.let { message -> item { Text(message, fontSize = 13.sp, color = Color(0xFFB91C1C)) } }
        items(recent) { item ->
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.fileName, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ImportInk)
                    Text(
                        "${item.added} added · ${item.leftOut} left out · ${item.rows} rows · ${item.importedAt.orEmpty()}",
                        fontSize = 12.sp,
                        color = ImportMuted,
                    )
                }
            }
        }
    }
}
