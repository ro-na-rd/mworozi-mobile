package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.data.MemberRow
import rw.mworozi.mobile.data.templateDate
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.ImportActorTypeDto
import rw.mworozi.mobile.net.AssociationImportRowDto
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.ImportResultDto
import rw.mworozi.mobile.net.addMemberByHand
import rw.mworozi.mobile.net.associationActorTypes

// Add a member by hand, as the prototype's Add a member: the same columns as the import template, checked by the server
// as one row of an import. The member is approved at once and gets an activation link by email.

private enum class MemberField(val label: String, val required: Boolean, val keyboard: KeyboardType = KeyboardType.Text) {
    FIRST("First name", true),
    LAST("Last name", true),
    PHONE("Phone number (07…)", true, KeyboardType.Phone),
    NID("National ID (16 digits)", true, KeyboardType.Number),
    EMAIL("Email", true, KeyboardType.Email),
    DISTRICT("District", true),
    SECTOR("Sector", true),
    CELL("Cell", true),
    VILLAGE("Village", false),
    FARM("Farm or business name", false),
    BORN("Date of birth (DD/MM/YYYY)", false, KeyboardType.Number),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssociationAddMemberPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val actorTypes = rememberAdminLoad(context, "association.actor-types.${me.association?.code}", ListSerializer(ImportActorTypeDto.serializer())) {
        context.api.associationActorTypes()
    }
    var values by remember { mutableStateOf(MemberField.entries.associateWith { "" }) }
    var actor by remember { mutableStateOf<ImportActorTypeDto?>(null) }
    var sex by remember { mutableStateOf("") }
    var farmType by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var issues by remember { mutableStateOf<List<AssociationImportRowDto>>(emptyList()) }
    var added by remember { mutableStateOf<ImportResultDto?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val farmTypes = when (me.association?.category) {
        "piggery" -> listOf("Breeding", "Fattening")
        "poultry" -> listOf("Broilers", "Layers")
        else -> emptyList()
    }
    val isFarmer = actor?.role == "farmer"
    val complete = MemberField.entries.filter { it.required }.all { values[it].orEmpty().isNotBlank() } && actor != null

    fun submit() {
        val chosen = actor ?: return
        busy = true
        issues = emptyList()
        added = null
        error = null
        scope.launch {
            try {
                val outcome = context.api.addMemberByHand(
                    MemberRow(
                        firstName = values[MemberField.FIRST].orEmpty(),
                        lastName = values[MemberField.LAST].orEmpty(),
                        phone = values[MemberField.PHONE].orEmpty().filter { it.isDigit() || it == '+' },
                        nationalId = values[MemberField.NID].orEmpty().filter { !it.isWhitespace() },
                        district = values[MemberField.DISTRICT].orEmpty(),
                        sector = values[MemberField.SECTOR].orEmpty(),
                        cell = values[MemberField.CELL].orEmpty(),
                        actorType = chosen.title,
                        village = values[MemberField.VILLAGE].orEmpty(),
                        farmName = values[MemberField.FARM].orEmpty(),
                        sex = sex,
                        dateOfBirth = templateDate(values[MemberField.BORN].orEmpty()),
                        farmType = if (isFarmer) farmType else "",
                        email = values[MemberField.EMAIL].orEmpty(),
                    ),
                    consent = consent,
                )
                if (outcome.result != null && outcome.result.added > 0) {
                    added = outcome.result
                    values = MemberField.entries.associateWith { "" }
                    actor = null
                    sex = ""
                    farmType = ""
                    consent = false
                } else if (outcome.issues.isNotEmpty()) {
                    issues = outcome.issues
                } else {
                    error = "The member was not added. Check the details and try again."
                }
            } catch (e: Throwable) {
                error = adminFailureText(e, context)
            } finally {
                busy = false
            }
        }
    }

    AdminList {
        item { BackButton(onBack) }
        item { ScreenTitle("Add a member", "The member is approved at once and gets a link by email to activate their account.") }
        added?.let { result ->
            item {
                AdminCard {
                    Text("Member added", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF15803D))
                    result.activations.forEach { activation ->
                        MutedText("${activation.name}: the activation link was sent to ${activation.email ?: "their email"}.")
                    }
                    MutedText("You can add another member below.")
                }
            }
        }
        MemberField.entries.forEach { field ->
            item {
                OutlinedTextField(
                    value = values[field].orEmpty(),
                    onValueChange = { value -> values = values + (field to value) },
                    label = { Text(field.label + if (field.required) " *" else "") },
                    singleLine = true,
                    enabled = !busy,
                    isError = issues.any { issue -> fieldKey(field) in issue.fields },
                    keyboardOptions = KeyboardOptions(keyboardType = field.keyboard),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Actor type *", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                val types = actorTypes.state.value
                if (types == null) {
                    LoadingOrMessage(actorTypes.state)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEach { type -> MemberChip(type.title, actor?.role == type.role, !busy) { actor = type } }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sex", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Female", "Male").forEach { option ->
                        MemberChip(option, sex == option, !busy) { sex = if (sex == option) "" else option }
                    }
                }
            }
        }
        if (isFarmer && farmTypes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Farm type", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        farmTypes.forEach { option ->
                            MemberChip(option, farmType == option, !busy) { farmType = if (farmType == option) "" else option }
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = consent, onCheckedChange = { consent = it }, enabled = !busy)
                Text("This person agreed to be registered by the association.", fontSize = 14.sp, color = AdminInk)
            }
        }
        if (issues.isNotEmpty()) {
            item {
                AdminCard {
                    Text("The member was not added", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFB91C1C))
                    issues.forEach { issue -> Text(issue.message ?: "Check the details.", fontSize = 14.sp, color = AdminInk) }
                }
            }
        }
        error?.let { item { Text(it, fontSize = 14.sp, color = Color(0xFFB91C1C)) } }
        item {
            SecondaryButton(if (busy) "Adding…" else "Add member", enabled = complete && consent && !busy, onClick = ::submit)
        }
        if (!complete) item { MutedText("Fill in every field marked * and choose the actor type.") }
    }
}

@Composable
private fun MemberChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AdminBlue.copy(alpha = 0.10f),
            selectedLabelColor = AdminBlue,
            labelColor = AdminInk,
        ),
    )
}

/** The import check's name for the field with a problem. */
private fun fieldKey(field: MemberField): String = when (field) {
    MemberField.FIRST, MemberField.LAST -> "name"
    MemberField.PHONE -> "phone"
    MemberField.NID -> "nid"
    MemberField.EMAIL -> "email"
    MemberField.DISTRICT -> "district"
    MemberField.SECTOR -> "sector"
    MemberField.CELL -> "cell"
    MemberField.VILLAGE -> "village"
    MemberField.FARM -> "farm"
    MemberField.BORN -> "born"
}
