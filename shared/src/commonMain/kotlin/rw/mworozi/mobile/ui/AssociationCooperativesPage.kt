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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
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
import rw.mworozi.mobile.net.AddAdminAssociationDto
import rw.mworozi.mobile.net.AdminAssociationRowDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.UpdateAdminAssociationDto

private val CooperativeInk = Color(0xFF09090B)
private val CooperativeMuted = Color(0xFF71717A)
private val CooperativeBlue = Color(0xFF0789CF)

private data class AssociationEditor(
    val association: AdminAssociationRowDto?,
    val name: String,
    val category: String,
    val shortName: String,
    val code: String,
    val active: Boolean,
)

@Composable
internal fun AssociationCooperativesPage(
    api: MworoziHttpApi,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var associations by remember { mutableStateOf<List<AdminAssociationRowDto>?>(null) }
    var categories by remember { mutableStateOf<List<CategoryDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<AssociationEditor?>(null) }
    var deleting by remember { mutableStateOf<AdminAssociationRowDto?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            associations = api.adminAssociations()
            categories = api.categories()
        } catch (e: ResponseException) {
            error = "Associations and cooperatives could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            error = "Connect to the internet to load associations and cooperatives."
        } catch (e: SerializationException) {
            error = "The server returned association data the app could not read."
        } finally {
            loading = false
        }
    }

    fun saveEditor() {
        val current = editor ?: return
        val name = current.name.trim()
        val code = current.code.trim()
        val shortName = current.shortName.trim()
        if (name.length !in 2..200) {
            error = "Enter a name between 2 and 200 characters."
            return
        }
        if (current.category !in categories.map { it.code }) {
            error = "Choose a valid association category."
            return
        }
        if (shortName.isNotEmpty() && shortName.length !in 1..20) {
            error = "The short name must be no more than 20 characters."
            return
        }
        if (current.association == null && code.isNotEmpty() && !code.matches(Regex("^[a-z0-9]+(-[a-z0-9]+)*$"))) {
            error = "Use lowercase letters, numbers and single dashes for the code."
            return
        }

        saving = true
        error = null
        scope.launch {
            try {
                val association = current.association
                if (association == null) {
                    api.addAdminAssociation(
                        AddAdminAssociationDto(
                            name = name,
                            category = current.category,
                            shortName = shortName.takeIf(String::isNotEmpty),
                            code = code.takeIf(String::isNotEmpty),
                        ),
                    )
                } else {
                    api.updateAdminAssociation(
                        association.code,
                        UpdateAdminAssociationDto(
                            name = name,
                            category = current.category.takeIf { it != association.category },
                            shortName = shortName,
                            active = current.active.takeIf { it != association.active },
                        ),
                    )
                }
                editor = null
                refresh++
            } catch (e: ResponseException) {
                error = "The association could not be saved (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "Connect to the internet to save this association."
            } catch (e: SerializationException) {
                error = "The server returned an association response the app could not read."
            } finally {
                saving = false
            }
        }
    }

    fun setActive(association: AdminAssociationRowDto, active: Boolean) {
        saving = true
        error = null
        scope.launch {
            try {
                api.updateAdminAssociation(association.code, UpdateAdminAssociationDto(active = active))
                refresh++
            } catch (e: ResponseException) {
                error = "The association status could not be changed (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "Connect to the internet to change the association status."
            } catch (e: SerializationException) {
                error = "The server returned an association response the app could not read."
            } finally {
                saving = false
            }
        }
    }

    fun deleteAssociation(association: AdminAssociationRowDto) {
        saving = true
        error = null
        scope.launch {
            try {
                api.deleteAdminAssociation(association.code)
                deleting = null
                refresh++
            } catch (e: ResponseException) {
                error = "The association could not be deleted (HTTP ${e.response.status.value}). Turn it off instead if it has members or administrators."
            } catch (e: IOException) {
                error = "Connect to the internet to delete this association."
            } finally {
                saving = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { Text("Back", color = CooperativeBlue) }
                TextButton(onClick = { refresh++ }, enabled = !loading && !saving) { Text("Refresh") }
            }
            Text("Associations & cooperatives", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = CooperativeInk)
            Text(
                "Manage the associations, unions and cooperatives available during registration.",
                fontSize = 14.sp,
                color = CooperativeMuted,
            )
            Text(
                "Turning one off hides it from new registrations but keeps existing records.",
                fontSize = 13.sp,
                color = CooperativeMuted,
            )
        }
        error?.let { message -> item { Text(message, fontSize = 14.sp, color = Color(0xFFB91C1C)) } }
        if (loading && associations == null) {
            item { CircularProgressIndicator() }
        }
        associations?.let { rows ->
            item {
                Button(
                    onClick = {
                        editor = AssociationEditor(
                            association = null,
                            name = "",
                            category = categories.firstOrNull()?.code.orEmpty(),
                            shortName = "",
                            code = "",
                            active = true,
                        )
                        error = null
                    },
                    enabled = !saving && categories.isNotEmpty(),
                ) { Text("Add association or cooperative") }
            }
            if (rows.isEmpty()) {
                item { Text("No associations are registered yet.", fontSize = 14.sp, color = CooperativeMuted) }
            }
            items(rows, key = { it.code }) { association ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(association.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = CooperativeInk)
                        Text(
                            listOfNotNull(
                                categories.firstOrNull { it.code == association.category }?.name
                                    ?: association.category,
                                association.shortName?.takeIf(String::isNotBlank),
                                "${association.members} members",
                                "${association.admins} administrators",
                            ).joinToString(" · "),
                            fontSize = 13.sp,
                            color = CooperativeMuted,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = association.active,
                                onCheckedChange = { setActive(association, it) },
                                enabled = !saving,
                            )
                            Text(
                                if (association.active) "Available for registration" else "Hidden from registration",
                                fontSize = 13.sp,
                                color = CooperativeInk,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    editor = AssociationEditor(
                                        association = association,
                                        name = association.name,
                                        category = association.category,
                                        shortName = association.shortName.orEmpty(),
                                        code = association.code,
                                        active = association.active,
                                    )
                                    error = null
                                },
                                enabled = !saving,
                            ) { Text("Edit") }
                            if (association.members == 0 && association.admins == 0) {
                                TextButton(
                                    onClick = { deleting = association },
                                    enabled = !saving,
                                ) { Text("Delete", color = Color(0xFFB91C1C)) }
                            }
                        }
                    }
                }
            }
        }
    }

    editor?.let { current ->
        AlertDialog(
            onDismissRequest = { if (!saving) editor = null },
            title = { Text(if (current.association == null) "Add association or cooperative" else "Edit association") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = current.name,
                        onValueChange = { editor = current.copy(name = it) },
                        label = { Text("Name") },
                        enabled = !saving,
                        singleLine = true,
                    )
                    Text("Category", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = CooperativeMuted)
                    categories.forEach { category ->
                        FilterChip(
                            selected = current.category == category.code,
                            onClick = { editor = current.copy(category = category.code) },
                            label = { Text(category.name) },
                            enabled = !saving && (
                                current.association == null ||
                                    current.association.members == 0 && current.association.admins == 0
                                ),
                        )
                    }
                    if (current.association == null) {
                        OutlinedTextField(
                            value = current.code,
                            onValueChange = { editor = current.copy(code = it) },
                            label = { Text("Code (optional; generated if blank)") },
                            enabled = !saving,
                            singleLine = true,
                        )
                    }
                    OutlinedTextField(
                        value = current.shortName,
                        onValueChange = { editor = current.copy(shortName = it) },
                        label = { Text("Short name (optional)") },
                        enabled = !saving,
                        singleLine = true,
                    )
                    if (current.association != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = current.active,
                                onCheckedChange = { editor = current.copy(active = it) },
                                enabled = !saving,
                            )
                            Text("Available for new registrations", fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = ::saveEditor, enabled = !saving && categories.isNotEmpty()) {
                    Text(if (saving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editor = null }, enabled = !saving) { Text("Cancel") }
            },
        )
    }

    deleting?.let { association ->
        AlertDialog(
            onDismissRequest = { if (!saving) deleting = null },
            title = { Text("Delete ${association.name}?") },
            text = { Text("This permanently removes the association. Turn it off instead if you need to keep it available for existing records.") },
            confirmButton = {
                TextButton(
                    onClick = { deleteAssociation(association) },
                    enabled = !saving,
                ) { Text(if (saving) "Deleting…" else "Delete", color = Color(0xFFB91C1C)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }, enabled = !saving) { Text("Cancel") }
            },
        )
    }
}
