package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.SystemSaveVetDto
import rw.mworozi.mobile.net.SystemVetAreaDto
import rw.mworozi.mobile.net.SystemVetCategoryDto
import rw.mworozi.mobile.net.SystemVetDto
import rw.mworozi.mobile.net.SystemVetInvitationDto
import rw.mworozi.mobile.net.addSystemVet
import rw.mworozi.mobile.net.updateSystemVet

// Adding or changing a veterinarian (the web's VetForm in vets-page.tsx). Once they activated their account, their
// phone, email and national ID stay as they are. A vet who registered themselves works in the value chains their
// associations approved, so those are not chosen here.

/** The most areas one vet covers, as the server allows. */
private const val MAX_VET_AREAS = 30

private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

private data class SystemVetFormValues(
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val email: String = "",
    val nationalId: String = "",
    val category: String = "",
    val licenceNumber: String = "",
    val licenceValidUntil: String = "",
    val worksFor: String = "",
    val employer: String = "",
    val specialisation: String = "",
    val yearsOfExperience: String = "",
    val valueChains: List<String> = emptyList(),
    val areas: List<SystemVetAreaDto> = emptyList(),
)

private fun valuesOf(vet: SystemVetDto?): SystemVetFormValues = if (vet == null) SystemVetFormValues() else SystemVetFormValues(
    firstName = vet.firstName,
    lastName = vet.lastName,
    phone = vet.phone.orEmpty(),
    email = vet.email.orEmpty(),
    nationalId = vet.nationalId.orEmpty(),
    category = vet.category,
    licenceNumber = vet.licenceNumber.orEmpty(),
    licenceValidUntil = vet.licenceValidUntil?.take(10).orEmpty(),
    worksFor = vet.worksFor.orEmpty(),
    employer = vet.employer.orEmpty(),
    specialisation = vet.specialisation.orEmpty(),
    yearsOfExperience = vet.yearsOfExperience?.toString().orEmpty(),
    valueChains = vet.valueChains.map { it.code },
    areas = vet.areas,
)

/**
 * The form, as a page. [onSaved] gets the new vet's name and activation link when one was added (null after a
 * change).
 */
@Composable
internal fun SystemVetForm(
    context: AdminContext,
    vet: SystemVetDto?,
    vetCategories: List<SystemVetCategoryDto>,
    valueChains: List<CategoryDto>,
    writer: SystemWriter,
    onSaved: (Pair<String, SystemVetInvitationDto>?) -> Unit,
    onCancel: () -> Unit,
) {
    var v by remember(vet?.id) { mutableStateOf(valuesOf(vet)) }
    var errors by remember(vet?.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    // A vet who registered themselves (or was added by an association) works in the value chains their associations approved.
    val self = vet != null && vet.source != "ADMIN"
    // Once they activated their account, the way they sign in stays theirs.
    val locked = vet != null && vet.status != "INVITED"
    val needsLicence = vetCategories.firstOrNull { it.code == v.category }?.requiresLicence == true
    val categoryOptions = vetCategories.filter { it.active || it.code == v.category }.map { it.code to it.name }
    val employerLabel = when (v.worksFor) {
        "GOVERNMENT" -> "Office"
        "PRIVATE_PRACTICE" -> "Practice name"
        "ASSOCIATION" -> "Association"
        else -> "Company"
    }
    val employerRequired = v.worksFor == "MANDATE_COMPANY" || v.worksFor == "GOVERNMENT"

    fun set(key: String, change: SystemVetFormValues.() -> SystemVetFormValues) {
        v = v.change()
        if (key in errors) errors = errors - key
    }

    fun save() {
        val found = mutableMapOf<String, String>()
        val nationalId = v.nationalId.filter { it.isDigit() }
        if (v.firstName.isBlank()) found["firstName"] = "Enter their first name."
        if (v.lastName.isBlank()) found["lastName"] = "Enter their last name."
        if (v.phone.isBlank()) found["phone"] = "Enter their phone number."
        if (!EMAIL.matches(v.email.trim())) found["email"] = "Enter a valid email: the activation link is sent there."
        if (v.nationalId.isNotBlank() && nationalId.length != 16) found["nationalId"] = "A national ID has 16 digits."
        if (v.category.isBlank()) found["category"] = "Choose their category."
        if (needsLicence && v.licenceNumber.isBlank()) found["licenceNumber"] = "Enter the licence number: this category needs one."
        if (v.licenceValidUntil.isNotBlank() && !DATE.matches(v.licenceValidUntil.trim())) found["licenceValidUntil"] = "Write the date as YYYY-MM-DD."
        val years = v.yearsOfExperience.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        if (v.yearsOfExperience.isNotBlank() && (years == null || years !in 0..60)) found["yearsOfExperience"] = "Enter a number from 0 to 60."
        if (v.worksFor.isBlank()) found["worksFor"] = "Choose who they work for."
        if (employerRequired && v.employer.isBlank()) found["employer"] = if (v.worksFor == "GOVERNMENT") "Enter the office." else "Enter the company."
        if (v.areas.isEmpty()) found["areaIds"] = "Add at least one area where they work."
        if (!self && v.valueChains.isEmpty()) found["valueChains"] = "Choose the value chains they serve."
        errors = found
        if (found.isNotEmpty()) {
            writer.error = "Check the fields marked in red."
            return
        }
        val body = SystemSaveVetDto(
            firstName = v.firstName.trim(),
            lastName = v.lastName.trim(),
            phone = v.phone.trim(),
            email = v.email.trim(),
            nationalId = nationalId.ifEmpty { null },
            category = v.category,
            licenceNumber = v.licenceNumber.trim().ifEmpty { null },
            licenceValidUntil = v.licenceValidUntil.trim().ifEmpty { null },
            worksFor = v.worksFor,
            employer = v.employer.trim().ifEmpty { null },
            specialisation = v.specialisation.trim().ifEmpty { null },
            yearsOfExperience = years,
            areaIds = v.areas.map { it.id },
            valueChains = if (self) null else v.valueChains,
        )
        val name = "${body.firstName} ${body.lastName}"
        var invited: Pair<String, SystemVetInvitationDto>? = null
        writer.run("The veterinarian could not be saved.", onDone = { onSaved(invited) }) {
            if (vet == null) {
                val result = context.api.addSystemVet(body)
                invited = result.invitation?.let { name to it }
                "$name added. The activation link was sent to ${body.email}."
            } else {
                context.api.updateSystemVet(vet.id, body)
                "$name's details saved."
            }
        }
    }

    AdminList {
        item { BackButton(onCancel) }
        item { ScreenTitle(if (vet == null) "Add veterinarian" else "Edit ${systemVetName(vet)}", if (vet == null) "They get an activation link by email to set their password." else null) }
        writer.error?.let { item { Text(it, fontSize = 14.sp, color = SystemDanger) } }
        item {
            AdminCard {
                Text("The person", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                SystemField("First name", v.firstName, enabled = !writer.busy, error = errors["firstName"]) { set("firstName") { copy(firstName = it.take(100)) } }
                SystemField("Last name", v.lastName, enabled = !writer.busy, error = errors["lastName"]) { set("lastName") { copy(lastName = it.take(100)) } }
                SystemField(
                    "Phone",
                    v.phone,
                    enabled = !writer.busy && !locked,
                    keyboard = KeyboardType.Phone,
                    error = errors["phone"],
                ) { set("phone") { copy(phone = it.take(20)) } }
                SystemField(
                    "Email",
                    v.email,
                    enabled = !writer.busy && !locked,
                    keyboard = KeyboardType.Email,
                    error = errors["email"],
                ) { set("email") { copy(email = it.take(200)) } }
                SystemField(
                    "National ID (optional)",
                    v.nationalId,
                    enabled = !writer.busy && !locked,
                    keyboard = KeyboardType.Number,
                    error = errors["nationalId"],
                ) { set("nationalId") { copy(nationalId = it.filter { c -> c.isDigit() }.take(16)) } }
                if (locked) MutedText("They activated their account: their phone, email and national ID stay as they are.")
            }
        }
        item {
            AdminCard {
                Text("Their work", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                Text("Category", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
                if (categoryOptions.isEmpty()) MutedText("The categories have not loaded. Connect to the internet and try again.")
                SystemChoiceChips(categoryOptions, v.category, enabled = !writer.busy) { code -> set("category") { copy(category = code) } }
                errors["category"]?.let { Text(it, fontSize = 12.sp, color = SystemDanger) }
                SystemField(
                    if (needsLicence) "Licence number" else "Licence number (optional)",
                    v.licenceNumber,
                    enabled = !writer.busy,
                    error = errors["licenceNumber"],
                ) { set("licenceNumber") { copy(licenceNumber = it.take(40)) } }
                SystemField(
                    "Licence valid until (optional)",
                    v.licenceValidUntil,
                    enabled = !writer.busy,
                    hint = "YYYY-MM-DD, for example 2027-12-31.",
                    error = errors["licenceValidUntil"],
                ) { set("licenceValidUntil") { copy(licenceValidUntil = it.take(10)) } }
                Text("Works for", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
                SystemChoiceChips(SYSTEM_VET_WORKS_FOR, v.worksFor, enabled = !writer.busy) { w -> set("worksFor") { copy(worksFor = w) } }
                errors["worksFor"]?.let { Text(it, fontSize = 12.sp, color = SystemDanger) }
                SystemField(
                    if (employerRequired) employerLabel else "$employerLabel (optional)",
                    v.employer,
                    enabled = !writer.busy,
                    error = errors["employer"],
                ) { set("employer") { copy(employer = it.take(120)) } }
                SystemField(
                    "Specialisation (optional)",
                    v.specialisation,
                    enabled = !writer.busy,
                    hint = "For example Poultry health.",
                ) { set("specialisation") { copy(specialisation = it.take(120)) } }
                SystemField(
                    "Years of experience (optional)",
                    v.yearsOfExperience,
                    enabled = !writer.busy,
                    keyboard = KeyboardType.Number,
                    error = errors["yearsOfExperience"],
                ) { set("yearsOfExperience") { copy(yearsOfExperience = it.filter { c -> c.isDigit() }.take(2)) } }
            }
        }
        item {
            AdminCard {
                Text("Value chains", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                if (self) {
                    MutedText("Decided by their associations.")
                    vet?.associations?.forEach { a ->
                        MutedText(
                            "${a.name}: " + when (a.status) {
                                "APPROVED" -> "approved"
                                "REJECTED" -> "turned down"
                                else -> "waiting"
                            },
                        )
                    }
                } else {
                    if (valueChains.isEmpty()) MutedText("The value chains have not loaded. Connect to the internet and try again.")
                    SystemMultiChoiceChips(
                        options = valueChains.map { it.code to it.name },
                        selected = v.valueChains,
                        enabled = !writer.busy,
                    ) { code, on ->
                        set("valueChains") { copy(valueChains = if (on) this.valueChains + code else this.valueChains - code) }
                    }
                    errors["valueChains"]?.let { Text(it, fontSize = 12.sp, color = SystemDanger) }
                }
            }
        }
        item {
            AdminCard {
                Text("Where they work", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                MutedText("Choose down to a district, sector, cell or village, and add as many areas as they need. Farmers near them find them.")
                SystemWorkAreasPicker(
                    api = context.api,
                    areas = v.areas,
                    enabled = !writer.busy,
                    onChange = { next -> set("areaIds") { copy(areas = next) } },
                )
                errors["areaIds"]?.let { Text(it, fontSize = 12.sp, color = SystemDanger) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemPrimaryButton(
                    if (writer.busy) "Saving…" else if (vet == null) "Add and send the link" else "Save",
                    enabled = !writer.busy,
                    modifier = Modifier.weight(1f),
                ) { save() }
                SecondaryButton("Cancel", enabled = !writer.busy, onClick = onCancel)
            }
        }
    }
}

/** Several choices, as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemMultiChoiceChips(
    options: List<Pair<String, String>>,
    selected: List<String>,
    enabled: Boolean,
    onToggle: (String, Boolean) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value in selected
            FilterChip(
                selected = on,
                onClick = { onToggle(value, !on) },
                enabled = enabled,
                label = { Text(label, fontSize = 13.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AdminBlue.copy(alpha = 0.12f),
                    selectedLabelColor = AdminBlue,
                ),
            )
        }
    }
}

/**
 * Where a vet works: Province → District → Sector → Cell → Village, adding the area where one stops (a whole
 * district, a sector, a cell or a village); then another. The places come from the server, so this needs a connection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemWorkAreasPicker(
    api: MworoziHttpApi,
    areas: List<SystemVetAreaDto>,
    enabled: Boolean,
    onChange: (List<SystemVetAreaDto>) -> Unit,
) {
    var path by remember { mutableStateOf<List<AdminAreaDto>>(emptyList()) }
    var options by remember { mutableStateOf<List<AdminAreaDto>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(path, attempt) {
        options = null
        message = null
        if (path.size >= 5) {
            options = emptyList()
            return@LaunchedEffect
        }
        try {
            options = if (path.isEmpty()) api.provinces() else api.children(path.last().id)
        } catch (e: ResponseException) {
            message = "The places could not be loaded (HTTP ${e.response.status.value})."
        } catch (e: IOException) {
            message = "No connection. Connect to the internet to choose places."
        } catch (e: SerializationException) {
            message = "The server sent places the app does not understand."
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (areas.isEmpty()) MutedText("No area added yet.")
        areas.forEach { area ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(systemAreaLabel(area), fontSize = 14.sp, color = AdminInk)
                    area.within?.takeIf { it.isNotBlank() }?.let { MutedText(it) }
                }
                TextButton(onClick = { onChange(areas - area) }, enabled = enabled) { Text("Remove", color = SystemDanger) }
            }
        }

        val levels = listOf("Province", "District", "Sector", "Cell", "Village")
        if (path.isNotEmpty()) {
            Text(path.joinToString(" › ") { it.name }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AdminInk)
            SystemButtonRow {
                TextButton(onClick = { path = path.dropLast(1) }, enabled = enabled) { Text("Up one level", color = AdminBlue) }
                TextButton(onClick = { path = emptyList() }, enabled = enabled) { Text("Start again", color = AdminBlue) }
            }
        }
        // From the district down, the place chosen last can be added.
        val deepest = path.lastOrNull()?.takeIf { path.size >= 2 }
        if (deepest != null) {
            val level = deepest.level?.uppercase() ?: levels[path.size - 1].uppercase()
            val already = areas.any { it.id == deepest.id }
            SystemPrimaryButton(
                if (already) "${deepest.name} is added" else "Add ${deepest.name} ${level.lowercase()}",
                enabled = enabled && !already && areas.size < MAX_VET_AREAS,
            ) {
                val parents = path.dropLast(1).drop(1).map { it.name }.reversed()
                onChange(
                    areas + SystemVetAreaDto(
                        id = deepest.id,
                        name = deepest.name,
                        level = level,
                        within = parents.joinToString(", ").ifBlank { null },
                        district = path.getOrNull(1)?.name,
                    ),
                )
                // Ready for the next area in the same district.
                path = path.take(2)
            }
            if (areas.size >= MAX_VET_AREAS) MutedText("At most $MAX_VET_AREAS areas.")
        }
        if (path.size < 5) {
            Text("Choose a ${levels[path.size].lowercase()}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AdminMuted)
            val list = options
            when {
                message != null -> {
                    MutedText(message.orEmpty())
                    SecondaryButton("Try again", enabled = enabled) { attempt++ }
                }
                list == null -> Spinner()
                list.isEmpty() -> MutedText("Nothing below this place.")
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { place ->
                        FilterChip(
                            selected = false,
                            onClick = { path = path + place },
                            enabled = enabled,
                            label = { Text(place.name, fontSize = 13.sp) },
                        )
                    }
                }
            }
        }
    }
}
