package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t

import rw.mworozi.mobile.net.AdminAreaDto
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
import androidx.compose.material3.FilterChip
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
                    OutlinedButton(onClick = viewModel::back, modifier = Modifier.weight(1f)) { Text(t("Back")) }
                }
                Button(
                    onClick = { if (state.step == Step.REVIEW) viewModel.submit() else viewModel.next() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (state.step == Step.REVIEW) t("Save and send") else "Next")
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
            StepProgress(index = state.step.ordinal, total = Step.entries.size, title = state.step.title)
            if (state.problems.isNotEmpty()) {
                SectionCard {
                    state.problems.forEach { problem ->
                        Text(problem, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            state.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            // Each step slides in from the side it comes from (forward: right, back: left).
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally(tween(280)) { if (forward) it / 5 else -it / 5 } + fadeIn(tween(280))) togetherWith
                        (slideOutHorizontally(tween(280)) { if (forward) -it / 5 else it / 5 } + fadeOut(tween(200)))
                },
                label = "step",
            ) { step ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (step) {
                        Step.ROLE -> RoleStep(state, viewModel)
                        Step.ABOUT -> AboutStep(state, viewModel)
                        Step.SITES -> SitesStep(state, viewModel)
                        Step.REVIEW -> ReviewStep(state, viewModel)
                    }
                }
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
    state.categories.forEachIndexed { index, category ->
        Appear(index) {
            ChoiceCard(
                selected = state.category?.code == category.code,
                title = category.name,
                description = category.description,
                image = categoryImage(category.code),
                onClick = { vm.selectCategory(category) },
            )
        }
    }

    state.category?.roles.orEmpty().forEachIndexed { index, role: RoleDto ->
        Appear(index) {
            ChoiceCard(
                selected = state.role?.code == role.code,
                title = role.title,
                description = role.description,
                onClick = { vm.selectRole(role) },
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    Text("Continue a saved registration", style = MaterialTheme.typography.titleMedium)
    if (state.signedIn) {
        OutlinedButton(onClick = vm::openMine) { Text("Open my saved registration") }
    } else {
        var savedEmail by remember { mutableStateOf("") }
        var savedPassword by remember { mutableStateOf("") }
        Text(
            t("Saved on the web or on another phone? Enter the email and password you saved with."),
            style = MaterialTheme.typography.bodySmall,
        )
        Field(t("Email"), savedEmail, keyboard = KeyboardType.Email) { savedEmail = it }
        Field(t("Password"), savedPassword, password = true) { savedPassword = it }
        OutlinedButton(onClick = { vm.openSaved(savedEmail, savedPassword) }) { Text("Open saved registration") }
    }
}

// ---- Step 2 ----

@Composable
private fun AboutStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val p = state.person
    val m = state.membership

    if (state.signedIn) {
        SectionCard {
            Text(
                t("You are signed in, so your name, phone, email and password are not asked again. Only the details below are needed."),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        SectionCard {
            SectionHeader(t("Your details"), t("Used to sign in and to follow your registration."))
            Field(t("First name"), p.firstName) { v -> vm.updatePerson { it.copy(firstName = v) } }
            Field(t("Last name"), p.lastName) { v -> vm.updatePerson { it.copy(lastName = v) } }
            Field(t("Phone (07…)"), p.phone, keyboard = KeyboardType.Phone, supporting = t("10 digits, e.g. 0787358142")) { v ->
                vm.updatePerson { it.copy(phone = v.filter { c -> c.isDigit() }.take(10)) }
            }
            Field(t("Email"), p.email, keyboard = KeyboardType.Email) { v -> vm.updatePerson { it.copy(email = v) } }
            Field(
                label = t("Password (12+ characters, letters and a number)"),
                value = p.password,
                password = true,
            ) { v -> vm.updatePerson { it.copy(password = v) } }
        }
    }

    if (state.isFarmer) {
        SectionCard {
            SectionHeader(t("Farmer details"), t("Required for farmers."))
            Field(t("National ID (16 digits)"), p.nationalId, keyboard = KeyboardType.Number) { v ->
                vm.updatePerson { it.copy(nationalId = v.filter { c -> c.isDigit() }.take(16)) }
            }
            Text(t("Gender"), style = MaterialTheme.typography.labelLarge)
            RadioRow(selected = p.gender == "FEMALE", label = t("Female")) { vm.updatePerson { it.copy(gender = "FEMALE") } }
            RadioRow(selected = p.gender == "MALE", label = t("Male")) { vm.updatePerson { it.copy(gender = "MALE") } }
            Field(t("Date of birth (YYYY-MM-DD)"), p.dateOfBirth) { v -> vm.updatePerson { it.copy(dateOfBirth = v) } }
            Text(t("Education level"), style = MaterialTheme.typography.labelLarge)
            if (state.educationOptions.isEmpty()) Text(t("Loading…"), style = MaterialTheme.typography.bodySmall)
            state.educationOptions.forEach { option ->
                RadioRow(selected = p.educationLevel == option.value, label = option.label) {
                    vm.updatePerson { it.copy(educationLevel = option.value) }
                }
            }
            YesNo(t("Do you have a disability?"), p.hasDisability) { v -> vm.updatePerson { it.copy(hasDisability = v) } }
        }
    }

    SectionCard {
        SectionHeader(t("Association"), t("Members are reviewed by their association. Others are reviewed by RAB."))
        YesNo(t("Are you a member of an association?"), m.isMember) { v -> vm.updateMembership { it.copy(isMember = v) } }
        if (m.isMember == true) {
            if (state.associations.isEmpty()) Text(t("Loading…"), style = MaterialTheme.typography.bodySmall)
            state.associations.forEach { association ->
                RadioRow(selected = m.associationCode == association.code, label = association.name) {
                    vm.updateMembership { it.copy(associationCode = association.code) }
                }
            }
            Field(t("Member ID (optional)"), m.memberId) { v -> vm.updateMembership { it.copy(memberId = v) } }
        }
    }

    SectionCard {
        SectionHeader(t("Business"))
        YesNo(t("Is your farm or business registered with RDB?"), m.rdbRegistered) { v ->
            vm.updateMembership { it.copy(rdbRegistered = v) }
        }
        if (m.rdbRegistered == true) {
            Field(t("TIN (9 digits)"), m.tin, keyboard = KeyboardType.Number) { v ->
                vm.updateMembership { it.copy(tin = v.filter { c -> c.isDigit() }.take(9)) }
            }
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
        SectionCard {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (state.sites.size > 1) "Site ${index + 1}" else t("Your farm or site"),
                    style = MaterialTheme.typography.titleMedium,
                )
                Field(t("Name"), site.name) { v -> vm.updateSite(index) { it.copy(name = v) } }
                Field(t("UPI (optional)"), site.upi) { v -> vm.updateSite(index) { it.copy(upi = v) } }

                OutlinedButton(
                    onClick = {
                        if (hasLocationPermission(context)) {
                            locate(index)
                        } else {
                            pendingSite = index
                            permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    },
                ) { Text(if (site.latitude == null) t("Record GPS location") else t("Record GPS location again")) }

                val lat = site.latitude
                val lng = site.longitude
                if (lat != null && lng != null) {
                    Text("GPS: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    when {
                        site.village != null && site.villageIsExact -> "Village: ${site.village.name}"
                        site.village != null -> "Nearest village: ${site.village.name}"
                        else -> t("Village: found when the registration is sent")
                    },
                    style = MaterialTheme.typography.bodySmall,
                )

                // The village can also be chosen from the lists, as on the web (the GPS point is still recorded).
                val browser = state.browser?.takeIf { it.site == index }
                if (browser == null) {
                    OutlinedButton(onClick = { vm.openVillageBrowser(index) }) { Text("Choose the village from the list") }
                } else {
                    VillageBrowserView(browser, onChoose = vm::chooseArea, onBack = vm::browserBack, onClose = vm::closeVillageBrowser)
                }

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

/** Choose a village one level at a time: province â†’ district â†’ sector â†’ cell â†’ village. */
@Composable
private fun VillageBrowserView(
    browser: VillageBrowser,
    onChoose: (AdminAreaDto) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    SectionCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (browser.path.isEmpty()) t("Choose the province") else browser.path.joinToString(" â€º ") { it.name },
                style = MaterialTheme.typography.bodySmall,
            )
            if (browser.loading) Text("Loading…")
            browser.options.forEach { area ->
                RadioRow(selected = false, label = area.name, description = area.level?.lowercase()) { onChoose(area) }
            }
            if (!browser.loading && browser.options.isEmpty()) Text("Nothing to choose here.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text(if (browser.path.isEmpty()) "Close" else "Back") }
                if (browser.path.isNotEmpty()) TextButton(onClick = onClose) { Text(t("Cancel")) }
            }
        }
    }
}

// ---- Step 4 ----

@Composable
private fun ReviewStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val p = state.person
    SectionCard {
        SectionHeader(t("Your registration"), t("Tap a section to change it."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.goTo(Step.ROLE) }) { Text(t("Category")) }
            OutlinedButton(onClick = { vm.goTo(Step.ABOUT) }) { Text(t("About you")) }
            OutlinedButton(onClick = { vm.goTo(Step.SITES) }) { Text(t("Farms")) }
        }
    }
    Text("Check the details", style = MaterialTheme.typography.titleMedium)
    if (!state.signedIn) {
        Text("Name: ${p.firstName} ${p.lastName}")
        Text("Phone: ${p.phone}")
    }
    Text("Category and role: ${state.category?.name.orEmpty()} Â· ${state.role?.title.orEmpty()}")
    Text("Sites: ${state.sites.size}")

    if (state.supportsDataManagers) {
        Text("Data managers (optional)", style = MaterialTheme.typography.titleMedium)
        Text(
            t("People who record for you, such as a family member or a hired helper. They get an email invitation to sign in."),
            style = MaterialTheme.typography.bodySmall,
        )
        state.helpers.forEachIndexed { index, helper ->
            SectionCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Data manager ${index + 1}", style = MaterialTheme.typography.titleSmall)
                    Field(t("Name"), helper.name) { v -> vm.updateHelper(index) { it.copy(name = v) } }
                    Field(t("Phone (07…)"), helper.phone, keyboard = KeyboardType.Phone, supporting = t("10 digits, e.g. 0787358142")) { v ->
                        vm.updateHelper(index) { it.copy(phone = v.filter { c -> c.isDigit() }.take(10)) }
                    }
                    Field(t("Email"), helper.email, keyboard = KeyboardType.Email) { v -> vm.updateHelper(index) { it.copy(email = v) } }
                    Text(t("Relationship"))
                    RELATIONSHIP_LABELS.forEach { (value, label) ->
                        RadioRow(selected = helper.relationship == value, label = label) {
                            vm.updateHelper(index) { it.copy(relationship = value) }
                        }
                    }
                    Text("What they can record")
                    DATA_MANAGER_ACCESS[state.category?.code].orEmpty().forEach { (value, label) ->
                        RadioRow(selected = helper.access == value, label = label) { vm.updateHelper(index) { it.copy(access = value) } }
                    }
                    if (state.sites.size > 1) {
                        Text("Sites they record for (none ticked: all of them)")
                        state.sites.forEachIndexed { siteIndex, site ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = siteIndex in helper.sites,
                                    onCheckedChange = { on ->
                                        vm.updateHelper(index) { h ->
                                            h.copy(sites = if (on) h.sites + siteIndex else h.sites - siteIndex)
                                        }
                                    },
                                )
                                Text(site.name.ifBlank { "Site ${siteIndex + 1}" })
                            }
                        }
                    }
                    TextButton(onClick = { vm.removeHelper(index) }) { Text("Remove this data manager") }
                }
            }
        }
        OutlinedButton(onClick = vm::addHelper, modifier = Modifier.fillMaxWidth()) { Text("Add a data manager") }
    }

    Spacer(Modifier.height(4.dp))
    Text(
        t("This is saved on this phone first. It is sent as soon as there is a connection, ") +
            "so you can finish here even without network.",
        style = MaterialTheme.typography.bodySmall,
    )
    OutlinedButton(onClick = vm::saveForLater, modifier = Modifier.fillMaxWidth()) { Text("Save for later") }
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
    if (password) {
        PasswordTextField(value = value, onValueChange = onChange, label = label, supporting = supporting)
        return
    }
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
    Text(question, style = MaterialTheme.typography.bodyMedium)
    // Two compact choices side by side, so each answer is one tap.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = value == true, onClick = { onChange(true) }, label = { Text(t("Yes")) })
        FilterChip(selected = value == false, onClick = { onChange(false) }, label = { Text(t("No")) })
    }
}

private fun hasLocationPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
