package rw.mworozi.mobile.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.data.currentLocation
import rw.mworozi.mobile.domain.RegistrationRules
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.ui.theme.MworoziTheme
import rw.mworozi.mobile.net.RoleDto

/** The four-step registration. Works offline: the result is saved on the phone and sent later. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(viewModel: RegistrationViewModel, onFinished: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.submitted) {
        if (state.submitted) onFinished()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.step.title) },
                navigationIcon = {
                    IconButton(onClick = { if (state.step == Step.ROLE) onFinished() else viewModel.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.step != Step.ROLE) {
                    OutlinedButton(onClick = viewModel::back, modifier = Modifier.weight(1f)) { Text("Back") }
                }
                Button(
                    onClick = { if (state.step == Step.REVIEW) viewModel.submit() else viewModel.next() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (state.step == Step.REVIEW) "Save and send" else "Next")
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.problems.isNotEmpty()) {
                Card {
                    Column(Modifier.padding(12.dp)) {
                        state.problems.forEach { problem ->
                            Text(problem, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            when (state.step) {
                Step.ROLE -> RoleStep(state, viewModel)
                Step.ABOUT -> AboutStep(state, viewModel)
                Step.SITES -> SitesStep(state, viewModel)
                Step.REVIEW -> ReviewStep(state, viewModel)
            }
        }
    }
}

// ---- Step 1 ----

@Composable
private fun RoleStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    if (state.loadingReference) Text("Loading the categories…")
    state.referenceError?.let { message ->
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = vm::loadCategories) { Text("Try again") }
    }

    Text("What do you do?", style = MaterialTheme.typography.titleMedium)
    state.categories.forEach { category ->
        RadioRow(selected = state.category?.code == category.code, label = category.name) {
            vm.selectCategory(category)
        }
    }

    state.category?.roles.orEmpty().forEach { role: RoleDto ->
        RadioRow(selected = state.role?.code == role.code, label = role.title, description = role.description) {
            vm.selectRole(role)
        }
    }
}

// ---- Step 2 ----

@Composable
private fun AboutStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val p = state.person
    val m = state.membership

    Text("Your details", style = MaterialTheme.typography.titleMedium)
    Field("First name", p.firstName) { v -> vm.updatePerson { it.copy(firstName = v) } }
    Field("Last name", p.lastName) { v -> vm.updatePerson { it.copy(lastName = v) } }
    Field("Phone (07…)", p.phone, keyboard = KeyboardType.Phone) { v -> vm.updatePerson { it.copy(phone = v) } }
    Field("Email", p.email, keyboard = KeyboardType.Email) { v -> vm.updatePerson { it.copy(email = v) } }
    Field(
        label = "Password (12+ characters, letters and a number)",
        value = p.password,
        password = true,
    ) { v -> vm.updatePerson { it.copy(password = v) } }

    if (state.isFarmer) {
        Text("Farmer details", style = MaterialTheme.typography.titleMedium)
        Field("National ID (16 digits)", p.nationalId, keyboard = KeyboardType.Number) { v ->
            vm.updatePerson { it.copy(nationalId = v.filter { c -> c.isDigit() }.take(16)) }
        }
        Text("Gender")
        RadioRow(selected = p.gender == "FEMALE", label = "Female") { vm.updatePerson { it.copy(gender = "FEMALE") } }
        RadioRow(selected = p.gender == "MALE", label = "Male") { vm.updatePerson { it.copy(gender = "MALE") } }
        Field("Date of birth (YYYY-MM-DD)", p.dateOfBirth) { v -> vm.updatePerson { it.copy(dateOfBirth = v) } }
        Text("Education level")
        if (state.educationOptions.isEmpty()) Text("Loading the education levels… connect to the internet once.")
        state.educationOptions.forEach { option ->
            RadioRow(selected = p.educationLevel == option.value, label = option.label) {
                vm.updatePerson { it.copy(educationLevel = option.value) }
            }
        }
        YesNo("Do you have a disability?", p.hasDisability) { v -> vm.updatePerson { it.copy(hasDisability = v) } }
    }

    Text("Association", style = MaterialTheme.typography.titleMedium)
    YesNo("Are you a member of an association?", m.isMember) { v -> vm.updateMembership { it.copy(isMember = v) } }
    if (m.isMember == true) {
        if (state.associations.isEmpty()) Text("Loading the associations… connect to the internet once.")
        state.associations.forEach { association ->
            RadioRow(selected = m.associationCode == association.code, label = association.name) {
                vm.updateMembership { it.copy(associationCode = association.code) }
            }
        }
        Field("Member ID (optional)", m.memberId) { v -> vm.updateMembership { it.copy(memberId = v) } }
    }

    Text("Business", style = MaterialTheme.typography.titleMedium)
    YesNo("Is your farm or business registered with RDB?", m.rdbRegistered) { v ->
        vm.updateMembership { it.copy(rdbRegistered = v) }
    }
    if (m.rdbRegistered == true) {
        Field("TIN (9 digits)", m.tin, keyboard = KeyboardType.Number) { v ->
            vm.updateMembership { it.copy(tin = v.filter { c -> c.isDigit() }.take(9)) }
        }
    }
}

// ---- Step 3 ----

@Composable
private fun SitesStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingSite by remember { mutableIntStateOf(-1) }

    fun locate(index: Int) {
        scope.launch {
            val location = context.currentLocation()
            if (location != null) vm.setSiteLocation(index, location.latitude, location.longitude)
            else vm.reportLocationUnavailable()
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it } && pendingSite >= 0) locate(pendingSite)
        else vm.reportLocationUnavailable()
    }

    state.locateMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

    state.sites.forEachIndexed { index, site ->
        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (state.sites.size > 1) "Site ${index + 1}" else "Your farm or site",
                    style = MaterialTheme.typography.titleMedium,
                )
                Field("Name", site.name) { v -> vm.updateSite(index) { it.copy(name = v) } }
                Field("UPI (optional)", site.upi) { v -> vm.updateSite(index) { it.copy(upi = v) } }

                OutlinedButton(
                    onClick = {
                        if (hasLocationPermission(context)) {
                            locate(index)
                        } else {
                            pendingSite = index
                            permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    },
                ) { Text(if (site.latitude == null) "Record GPS location" else "Record GPS location again") }

                val lat = site.latitude
                val lng = site.longitude
                if (lat != null && lng != null) {
                    Text("GPS: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    when {
                        site.village != null && site.villageIsExact -> "Village: ${site.village.name}"
                        site.village != null -> "Nearest village: ${site.village.name}"
                        else -> "Village: found when the registration is sent"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )

                state.questions
                    .filter { RegistrationRules.isAsked(it, site.answers) }
                    .forEach { question ->
                        QuestionField(question, site.answers[question.key]) { value ->
                            vm.setAnswer(index, question.key, value)
                        }
                    }

                if (state.sites.size > 1) {
                    TextButton(onClick = { vm.removeSite(index) }) { Text("Remove this site") }
                }
            }
        }
    }

    OutlinedButton(onClick = vm::addSite, modifier = Modifier.fillMaxWidth()) { Text("Add another site") }
}

@Composable
private fun QuestionField(question: QuestionDto, answer: JsonElement?, onChange: (JsonElement?) -> Unit) {
    val label = if (question.required) "${question.label} *" else question.label
    when (question.type) {
        "number" -> Field(
            label = label,
            value = (answer as? JsonPrimitive)?.content.orEmpty(),
            keyboard = KeyboardType.Number,
            supporting = question.hint,
        ) { text ->
            onChange(
                when {
                    text.isBlank() -> null
                    text.toLongOrNull() != null -> JsonPrimitive(text.toLong())
                    text.toDoubleOrNull() != null -> JsonPrimitive(text.toDouble())
                    else -> JsonPrimitive(text) // Kept as text, so the form reports it is not a number.
                },
            )
        }

        "choice" -> {
            Text(label)
            question.options.orEmpty().forEach { option ->
                RadioRow(
                    selected = (answer as? JsonPrimitive)?.content == option.value,
                    label = option.label,
                    description = option.hint,
                ) { onChange(JsonPrimitive(option.value)) }
            }
        }

        "multi" -> {
            Text(label)
            val chosen = (answer as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
            question.options.orEmpty().forEach { option ->
                val selected = option.value in chosen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = selected, role = Role.Checkbox) {
                            val next = if (selected) chosen - option.value else chosen + option.value
                            onChange(if (next.isEmpty()) null else JsonArray(next.map { JsonPrimitive(it) }))
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = selected, onCheckedChange = null)
                    Text(option.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        else -> Field(
            label = label,
            value = (answer as? JsonPrimitive)?.content.orEmpty(),
            supporting = question.hint,
        ) { text -> onChange(text.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) }) }
    }
}

// ---- Step 4 ----

@Composable
private fun ReviewStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val p = state.person
    Text("Check the details", style = MaterialTheme.typography.titleMedium)
    Text("Name: ${p.firstName} ${p.lastName}")
    Text("Phone: ${p.phone}")
    Text("Category and role: ${state.category?.name.orEmpty()} · ${state.role?.title.orEmpty()}")
    Text("Sites: ${state.sites.size}")
    Text(
        "This is saved on this phone first. It is sent as soon as there is a connection, " +
            "so you can finish here even without network.",
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = state.declaration, onCheckedChange = { vm.setDeclaration(it) })
        Text("I confirm that the information is correct, and I accept the privacy notice.")
    }
}

// ---- Small building blocks ----

@Composable
private fun Field(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    supporting: String? = null,
    onChange: (String) -> Unit,
) {
    val support: (@Composable () -> Unit)? = supporting?.let { text -> @Composable { Text(text) } }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = support,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RadioRow(selected: Boolean, label: String, description: String? = null, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(label)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun YesNo(question: String, value: Boolean?, onChange: (Boolean) -> Unit) {
    Text(question)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        RadioRow(selected = value == true, label = "Yes") { onChange(true) }
        RadioRow(selected = value == false, label = "No") { onChange(false) }
    }
}

private fun hasLocationPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
