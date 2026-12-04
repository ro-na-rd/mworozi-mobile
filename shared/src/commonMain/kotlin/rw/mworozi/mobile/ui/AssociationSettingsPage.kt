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
import rw.mworozi.mobile.net.AssociationSettingListDto
import rw.mworozi.mobile.net.AssociationSettingOptionDto
import rw.mworozi.mobile.net.AssociationSettingRuleDto
import rw.mworozi.mobile.net.AssociationSettingsDto
import rw.mworozi.mobile.net.ChangeAssociationSettingOptionDto
import rw.mworozi.mobile.net.ChangeAssociationSettingRuleDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.NewAssociationSettingOptionDto

private val SettingsInk = Color(0xFF09090B)
private val SettingsMuted = Color(0xFF71717A)
private val SettingsBlue = Color(0xFF0789CF)

private data class SettingOptionEditor(
    val list: AssociationSettingListDto,
    val option: AssociationSettingOptionDto?,
    val label: String,
    val active: Boolean,
    val colour: String,
    val hint: String,
    val move: String?,
)

private data class SettingRuleEditor(
    val rule: AssociationSettingRuleDto,
    val value: String,
    val reason: String,
)

@Composable
internal fun AssociationSettingsPage(
    api: MworoziHttpApi,
    canManage: Boolean,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<AssociationSettingsDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var optionEditor by remember { mutableStateOf<SettingOptionEditor?>(null) }
    var ruleEditor by remember { mutableStateOf<SettingRuleEditor?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            settings = api.associationSettings()
        } catch (e: ResponseException) {
            error = "Association settings could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            error = "Connect to the internet to load association settings."
        } catch (e: SerializationException) {
            error = "The server returned settings the app could not read."
        } finally {
            loading = false
        }
    }

    fun saveOption() {
        val editor = optionEditor ?: return
        if (editor.label.isBlank()) {
            error = "Enter a label for this option."
            return
        }
        saving = true
        error = null
        scope.launch {
            try {
                settings = if (editor.option == null) {
                    api.addAssociationSettingOption(
                        editor.list.name,
                        NewAssociationSettingOptionDto(
                            label = editor.label.trim(),
                            colour = editor.colour.trim().takeIf(String::isNotBlank),
                            hint = editor.hint.trim().takeIf(String::isNotBlank),
                        ),
                    )
                } else {
                    api.changeAssociationSettingOption(
                        editor.list.name,
                        editor.option.value,
                        ChangeAssociationSettingOptionDto(
                            label = editor.label.trim(),
                            active = editor.active.takeIf { it != editor.option.active },
                            move = editor.move,
                            colour = editor.colour.trim().takeIf(String::isNotBlank),
                            hint = editor.hint.trim(),
                        ),
                    )
                }
                optionEditor = null
            } catch (e: ResponseException) {
                error = "The option could not be saved (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "Connect to the internet to save this option."
            } catch (e: SerializationException) {
                error = "The server returned updated settings the app could not read."
            } finally {
                saving = false
            }
        }
    }

    fun saveRule() {
        val editor = ruleEditor ?: return
        val value = editor.value.trim().toDoubleOrNull()
        if (value == null || value !in editor.rule.min..editor.rule.max) {
            error = "Enter a number from ${editor.rule.min} to ${editor.rule.max}."
            return
        }
        if (editor.reason.isBlank()) {
            error = "Enter why this rule is changing."
            return
        }
        saving = true
        error = null
        scope.launch {
            try {
                settings = api.changeAssociationSettingRule(
                    editor.rule.name,
                    ChangeAssociationSettingRuleDto(value, editor.reason.trim()),
                )
                ruleEditor = null
            } catch (e: ResponseException) {
                error = "The rule could not be saved (HTTP ${e.response.status.value})."
            } catch (e: IOException) {
                error = "Connect to the internet to save this rule."
            } catch (e: SerializationException) {
                error = "The server returned updated settings the app could not read."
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
                TextButton(onClick = onBack) { Text("Back", color = SettingsBlue) }
                TextButton(onClick = { refresh++ }, enabled = !loading && !saving) { Text("Refresh") }
            }
            Text("Association settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = SettingsInk)
            settings?.association?.takeIf(String::isNotBlank)?.let {
                Text(it, fontSize = 14.sp, color = SettingsMuted)
            }
            if (!canManage) {
                Text("Read-only access", fontSize = 13.sp, color = SettingsMuted)
            }
        }
        error?.let { message -> item { Text(message, fontSize = 14.sp, color = Color(0xFFB91C1C)) } }
        if (loading && settings == null) {
            item { CircularProgressIndicator() }
        }
        settings?.let { current ->
            if (current.lists.isNotEmpty()) {
                item { Text("Lists", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = SettingsInk) }
            }
            items(current.lists, key = { "list-${it.name}" }) { list ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(list.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = SettingsInk)
                        list.description?.takeIf(String::isNotBlank)?.let {
                            Text(it, fontSize = 13.sp, color = SettingsMuted)
                        }
                        list.options.forEach { option ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(option.label, fontSize = 14.sp, color = SettingsInk)
                                    val detail = listOfNotNull(
                                        option.value.takeIf(String::isNotBlank),
                                        option.hint?.takeIf(String::isNotBlank),
                                        if (!option.active) "Inactive" else null,
                                    ).joinToString(" · ")
                                    if (detail.isNotBlank()) Text(detail, fontSize = 12.sp, color = SettingsMuted)
                                }
                                if (canManage) {
                                    TextButton(
                                        onClick = {
                                            optionEditor = SettingOptionEditor(
                                                list = list,
                                                option = option,
                                                label = option.label,
                                                active = option.active,
                                                colour = option.colour.orEmpty(),
                                                hint = option.hint.orEmpty(),
                                                move = null,
                                            )
                                            error = null
                                        },
                                        enabled = !saving,
                                    ) { Text("Edit") }
                                }
                            }
                        }
                        if (canManage && !list.fixed) {
                            OutlinedButton(
                                onClick = {
                                    optionEditor = SettingOptionEditor(
                                        list = list,
                                        option = null,
                                        label = "",
                                        active = true,
                                        colour = "",
                                        hint = "",
                                        move = null,
                                    )
                                    error = null
                                },
                                enabled = !saving,
                            ) { Text("Add option", color = SettingsBlue) }
                        }
                    }
                }
            }
            if (current.rules.isNotEmpty()) {
                item { Text("Production rules", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = SettingsInk) }
            }
            items(current.rules, key = { "rule-${it.name}" }) { rule ->
                RuleCard(
                    rule = rule,
                    canManage = canManage,
                    enabled = !saving,
                    onEdit = {
                        ruleEditor = SettingRuleEditor(rule, rule.value.toString(), "")
                        error = null
                    },
                )
            }
        }
    }

    optionEditor?.let { editor ->
        AlertDialog(
            onDismissRequest = { if (!saving) optionEditor = null },
            title = { Text(if (editor.option == null) "Add option" else "Edit ${editor.option.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editor.label,
                        onValueChange = { optionEditor = editor.copy(label = it) },
                        label = { Text("Label") },
                        enabled = !saving,
                        singleLine = true,
                    )
                    if (editor.list.colours) {
                        OutlinedTextField(
                            value = editor.colour,
                            onValueChange = { optionEditor = editor.copy(colour = it) },
                            label = { Text("Colour (hex)") },
                            enabled = !saving,
                            singleLine = true,
                        )
                    }
                    OutlinedTextField(
                        value = editor.hint,
                        onValueChange = { optionEditor = editor.copy(hint = it) },
                        label = { Text("Note") },
                        enabled = !saving,
                        singleLine = true,
                    )
                    if (editor.option != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = editor.active,
                                onCheckedChange = { optionEditor = editor.copy(active = it) },
                                enabled = !saving && !editor.option.locked && !editor.list.fixed,
                            )
                            Text("Active", fontSize = 14.sp)
                        }
                        if (!editor.list.fixed) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { optionEditor = editor.copy(move = "up") },
                                    enabled = !saving,
                                ) { Text("Move up") }
                                TextButton(
                                    onClick = { optionEditor = editor.copy(move = "down") },
                                    enabled = !saving,
                                ) { Text("Move down") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = ::saveOption, enabled = !saving) {
                    Text(if (saving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { optionEditor = null }, enabled = !saving) { Text("Cancel") }
            },
        )
    }

    ruleEditor?.let { editor ->
        AlertDialog(
            onDismissRequest = { if (!saving) ruleEditor = null },
            title = { Text(editor.rule.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    editor.rule.description?.takeIf(String::isNotBlank)?.let {
                        Text(it, fontSize = 13.sp, color = SettingsMuted)
                    }
                    OutlinedTextField(
                        value = editor.value,
                        onValueChange = { ruleEditor = editor.copy(value = it) },
                        label = { Text(editor.rule.unit?.takeIf(String::isNotBlank) ?: "Value") },
                        enabled = !saving,
                        singleLine = true,
                    )
                    Text(
                        "Allowed: ${editor.rule.min}-${editor.rule.max}; default ${editor.rule.defaultValue}",
                        fontSize = 12.sp,
                        color = SettingsMuted,
                    )
                    OutlinedTextField(
                        value = editor.reason,
                        onValueChange = { ruleEditor = editor.copy(reason = it) },
                        label = { Text("Reason for change") },
                        enabled = !saving,
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = ::saveRule, enabled = !saving) {
                    Text(if (saving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { ruleEditor = null }, enabled = !saving) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun RuleCard(
    rule: AssociationSettingRuleDto,
    canManage: Boolean,
    enabled: Boolean,
    onEdit: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(rule.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = SettingsInk)
                rule.description?.takeIf(String::isNotBlank)?.let {
                    Text(it, fontSize = 12.sp, color = SettingsMuted)
                }
                Text(
                    "${rule.value} ${rule.unit.orEmpty()} · default ${rule.defaultValue}",
                    fontSize = 13.sp,
                    color = SettingsMuted,
                )
            }
            if (canManage) {
                TextButton(onClick = onEdit, enabled = enabled) { Text("Change") }
            }
        }
    }
}
