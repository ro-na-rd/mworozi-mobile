package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.i18n.tf

import rw.mworozi.mobile.net.AdminAreaDto
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.R
import rw.mworozi.mobile.data.currentLocation
import rw.mworozi.mobile.domain.RegistrationRules
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.RoleDto
import rw.mworozi.mobile.ui.theme.BrandText
import rw.mworozi.mobile.ui.theme.Muted
import rw.mworozi.mobile.ui.theme.SuccessContainer
import rw.mworozi.mobile.ui.theme.SuccessText

/**
 * The four-step registration, as the design's onboarding: a header with the logo and progress, then each step with
 * its number, title and a short line, and a footer with Back and Next. Works offline: the result is saved on the
 * phone and sent later.
 */
@Composable
fun RegistrationScreen(viewModel: RegistrationViewModel, onFinished: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color.White,
        topBar = { RegistrationHeader(state) },
        bottomBar = {
            if (!state.submitted) Column(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (state.step != Step.ROLE) {
                        TextButton(onClick = viewModel::back) { Text(t("Back"), fontSize = 13.sp, color = Muted) }
                    } else {
                        Text(t("Fields are required unless marked optional."), fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                    }
                    PrimaryButton(
                        onClick = { if (state.step == Step.REVIEW) viewModel.submit() else viewModel.next() },
                        modifier = Modifier,
                        enabled = !state.sending,
                    ) {
                        Text(
                            when {
                                state.step != Step.REVIEW -> t("Save and continue")
                                state.sending -> t("Sending…")
                                else -> t("Submit for approval")
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        },
    ) { padding ->
        if (state.submitted) {
            SubmittedPanel(state, viewModel, onFinished, Modifier.padding(padding))
            return@Scaffold
        }
        val scroll = rememberScrollState()
        // The problems are at the top of the page: brought into view when they appear (e.g. after Submit).
        LaunchedEffect(state.problems) { if (state.problems.isNotEmpty()) scroll.animateScrollTo(0) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (state.step == Step.REVIEW) t("Last step")
                    else String.format(t("Step %1\$d of %2\$d"), state.step.ordinal + 1, Step.entries.size),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = BrandText,
                )
                Text(
                    stepTitle(state),
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(stepLead(state), fontSize = 13.sp, color = Muted)
            }
            if (state.problems.isNotEmpty()) {
                FormCard {
                    // Announced to screen readers when they appear.
                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                        state.problems.forEach { problem ->
                            Text(problem, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            state.notice?.let { Text(it, fontSize = 13.sp) }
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
            HelpBox()
        }
    }
}

/** The help desk, on every step. Shown only once its number or email is set in the build (not yet provided). */
@Composable
private fun HelpBox() {
    val phone = rw.mworozi.mobile.BuildConfig.HELP_PHONE
    val email = rw.mworozi.mobile.BuildConfig.HELP_EMAIL
    if (phone.isBlank() && email.isBlank()) return
    FormCard {
        Text(t("Need help?"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (phone.isNotBlank()) Text("${t("Help desk")}: $phone", fontSize = 13.sp)
        if (email.isNotBlank()) Text("${t("Email")}: $email", fontSize = 13.sp)
    }
}

/** Which production types each kind of poultry can have, as the design's poultry screens. */
private val POULTRY_PRODUCTIONS = mapOf(
    "chicks" to setOf("layer", "broiler", "dual", "indigenous"),
    "other-poultry" to setOf("turkey", "duck"),
)

/**
 * What the design shows after a registration is submitted: a confirmation, what was sent, what happens next, and
 * the two ways on (back home, or another registration). Saved on the phone first, so it does not wait for the server.
 */
@Composable
private fun SubmittedPanel(state: RegistrationUiState, vm: RegistrationViewModel, onFinished: () -> Unit, modifier: Modifier) {
    val name = "${state.person.firstName.trim()} ${state.person.lastName.trim()}".trim()
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(SuccessContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("✓", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = SuccessText)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                t("Registration submitted"),
                fontSize = 20.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            // Who reviews it: the association for a member, RAB for everyone else (as the web's Submitted page).
            val isMember = state.membership.isMember == true
            val approverName = if (isMember) {
                state.associations.firstOrNull { it.code == state.membership.associationCode }?.name ?: t("your association")
            } else {
                "RAB"
            }
            Text(
                tf("Thank you, %1\$s.", name.ifBlank { t("farmer") }) + " " +
                    if (state.submittedSent) {
                        tf("Your registration has been sent to %1\$s for approval.", approverName) + " " +
                            t("You can sign in once it is approved.")
                    } else {
                        tf("Your registration will be sent to %1\$s for approval.", approverName) + " " +
                            t("It is saved on this phone and sent as soon as there is a connection.")
                    },
                fontSize = 13.sp,
                color = Muted,
            )
            state.submittedReference?.let { reference ->
                FormCard {
                    Text(t("Registration number"), fontSize = 12.sp, color = Muted)
                    Text(reference, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
            FormCard {
                val unit = siteUnit(state)
                val count = state.sites.size
                Text(
                    listOf(name, state.category?.name.orEmpty(), state.role?.title.orEmpty(), "$count ${if (count == 1) unit.one else unit.many}")
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    fontSize = 13.sp,
                )
                StatusChip(
                    if (state.submittedSent) "${t("Awaiting approval")} · ${if (isMember) t("association") else "RAB"}"
                    else t("Waiting for a connection"),
                    ChipTone.WAIT,
                )
            }
            FormCard {
                FormHeading(t("What happens next"))
                listOf(
                    t("Registration submitted") to t("Today."),
                    if (isMember) {
                        tf("%1\$s reviews and approves", approverName) to
                            t("Your association checks your membership and your details. Usually within 3 working days.")
                    } else {
                        t("RAB reviews and approves") to
                            t("You are not linked to an association, so a RAB officer approves you. They may call you about what you registered.")
                    },
                    t("Use mworozi") to tf(
                        "Sign in any time with %1\$s and the password you chose. Once approved, your details appear on your page.",
                        state.person.email.trim().ifEmpty { t("your email") },
                    ),
                ).forEachIndexed { index, (title, line) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (index == 0) "✓" else "${index + 1}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BrandText)
                        Column {
                            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(line, fontSize = 12.sp, color = Muted)
                        }
                    }
                }
            }
        }
        PrimaryButton(onClick = onFinished, modifier = Modifier.fillMaxWidth()) {
            Text(t("Back to home"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        SecondaryButton(onClick = vm::reset, modifier = Modifier.fillMaxWidth()) {
            Text(t("Register another category"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** The design's tricolour (blue, yellow, green) above the logo. */
@Composable
private fun RegistrationHeader(state: RegistrationUiState) {
    Column(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(3.dp)) {
            Box(Modifier.weight(2f).fillMaxHeight().background(Color(0xFF02A1E3)))
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFAD201)))
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF20603D)))
        }
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.mworozi_logo),
                contentDescription = "Republic of Rwanda · Mworozi Farmer Association",
                modifier = Modifier.height(24.dp),
            )
            Spacer(Modifier.weight(1f))
            // The chosen category and role, as the design's header chip (issue #74).
            state.category?.let { category ->
                Text(
                    listOfNotNull(category.name, state.role?.title).joinToString(" · "),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = BrandText,
                    maxLines = 1,
                    modifier = Modifier
                        .background(BrandText.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

/** What one farm is called: a farm, an apiary, or a business site (as the web's unitFor). */
private data class SiteUnit(val one: String, val title: String, val many: String)

private fun siteUnit(state: RegistrationUiState): SiteUnit = when {
    state.role != null && !state.isFarmer -> SiteUnit(t("site"), t("Site"), t("business sites"))
    state.category?.code == "apiculture" -> SiteUnit(t("apiary"), t("Apiary"), t("apiaries"))
    else -> SiteUnit(t("farm"), t("Farm"), t("farms"))
}

/** The name field of a farm card, as the web's placeNameLabel. */
private fun placeNameLabel(state: RegistrationUiState): String = when {
    state.role == null || state.isFarmer -> if (state.category?.code == "apiculture") t("Apiary name") else t("Farm name")
    else -> when (state.role.code) {
        "hatchery" -> t("Hatchery name")
        "feed" -> t("Feed mill name")
        "importer" -> t("Company name")
        "vet" -> t("Practice or clinic name")
        "breeder" -> t("Farm or business name")
        "slaughter" -> t("Slaughterhouse name")
        "processor" -> t("Processing facility name")
        else -> t("Business name")
    }
}

private fun placeNamePlaceholder(state: RegistrationUiState): String? = when {
    state.role != null && !state.isFarmer -> null
    state.category?.code == "apiculture" -> t("e.g. Rwiri apiary")
    else -> t("e.g. Byumba Broiler Farm")
}

/** The step's title, as the web and the design word it. */
private fun stepTitle(state: RegistrationUiState): String = when (state.step) {
    Step.ROLE -> t("What do you do?")
    Step.ABOUT -> t("About you")
    Step.SITES -> if (state.role != null && !state.isFarmer) t("Your business sites") else "${t("Your")} ${siteUnit(state).many}"
    Step.REVIEW -> t("Review and submit")
}

/** The line under the step title, as the web and the design word it. */
private fun stepLead(state: RegistrationUiState): String = when (state.step) {
    Step.ROLE -> t("Choose your category and your role in its value chain. This decides which questions we ask next.")
    Step.ABOUT -> t(
        "Association members are approved by their national association. If you are not a member, RAB (Rwanda Agriculture and Animal Resources Development Board) approves your registration.",
    )
    Step.SITES -> tf("Add each %1\$s: its location down to the village, then pin it on the map.", siteUnit(state).one)
    Step.REVIEW -> t("Check your answers. Nothing is sent until you press Submit for approval.")
}

// ---- Step 1 ----

@Composable
private fun RoleStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    if (state.loadingReference) Text(t("Loading the categories…"))
    state.referenceError?.let { message ->
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = vm::loadCategories) { Text(t("Try again")) }
    }

    FormCard {
        FormHeading(t("Category"), t("You can add another later."))
        state.categories.forEachIndexed { index, category ->
            Appear(index) {
                ChoiceRow(
                    selected = state.category?.code == category.code,
                    title = category.name,
                    description = category.description,
                    icon = { CategoryGlyph(category.code, BrandText) },
                    onClick = { vm.selectCategory(category) },
                )
            }
        }
    }

    state.category?.roles.orEmpty().takeIf { it.isNotEmpty() }?.let { roles ->
        FormCard {
            FormHeading(t("Role"))
            roles.forEachIndexed { index, role: RoleDto ->
                Appear(index) {
                    ChoiceRow(
                        selected = state.role?.code == role.code,
                        title = role.title,
                        description = role.description,
                        onClick = { vm.selectRole(role) },
                    )
                }
            }
        }
    }

    if (state.role != null) {
        FormCard {
            FormHeading(t("What you need"))
            rw.mworozi.mobile.domain.RegistrationValidation.whatYouNeed(state.category?.code).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("✓", fontSize = 13.sp, color = BrandText, fontWeight = FontWeight.SemiBold)
                    Text(t(line), fontSize = 13.sp)
                }
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    // The saved-registration form is folded away behind one link, as the design keeps it out of the way.
    var showSaved by remember { mutableStateOf(false) }
    TextButton(onClick = { showSaved = !showSaved }) {
        Text(t("Saved on the web or another phone? Continue it"), fontSize = 13.sp, color = BrandText, fontWeight = FontWeight.Medium)
    }
    if (showSaved) {
        FormCard {
            FormHeading(t("Continue a saved registration"))
            if (state.signedIn) {
                SecondaryButton(onClick = vm::openMine) { Text(t("Open my saved registration"), fontSize = 14.sp) }
            } else {
                var savedEmail by remember { mutableStateOf("") }
                var savedPassword by remember { mutableStateOf("") }
                Text(
                    t("Saved on the web or on another phone? Enter the email and password you saved with."),
                    fontSize = 12.sp,
                    color = Muted,
                )
                Field(t("Email"), savedEmail, keyboard = KeyboardType.Email) { savedEmail = it }
                Field(t("Password"), savedPassword, password = true) { savedPassword = it }
                SecondaryButton(onClick = { vm.openSaved(savedEmail, savedPassword) }) {
                    Text(t("Open saved registration"), fontSize = 14.sp)
                }
            }
        }
    }
}

// ---- Step 2 ----

@Composable
private fun AboutStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val p = state.person
    val m = state.membership

    // The order and wording of the web's About step and the design: membership, RDB, then the person.
    FormCard {
        FormHeading(t("Association member?"), t("Of an association."))
        YesNo(t("Are you a member of an association?"), m.isMember) { v -> vm.updateMembership { it.copy(isMember = v) } }
        if (m.isMember == true) {
            FormHeading(t("Your association"), t("It approves your registration."))
            if (state.associations.isEmpty()) Text(t("Loading…"), style = MaterialTheme.typography.bodySmall)
            state.associations.forEach { association ->
                RadioRow(selected = m.associationCode == association.code, label = association.name) {
                    vm.updateMembership { it.copy(associationCode = association.code) }
                }
            }
            Field(
                t("Member ID (optional)"),
                m.memberId,
                supporting = t("On your membership card, if you have one."),
            ) { v -> vm.updateMembership { it.copy(memberId = v) } }
            if (m.memberId.isNotBlank()) MemberCheck(state, vm)
        }
    }

    FormCard {
        FormHeading(t("Registered with RDB?"), t("Rwanda Development Board."))
        YesNo(
            if (state.isFarmer) t("Is your farm registered with RDB?") else t("Is your business registered with RDB?"),
            m.rdbRegistered,
        ) { v -> vm.updateMembership { it.copy(rdbRegistered = v) } }
        if (m.rdbRegistered == true) {
            Field(t("TIN"), m.tin, keyboard = KeyboardType.Number, supporting = t("9 digits, from your RDB registration.")) { v ->
                vm.updateMembership { it.copy(tin = v.filter { c -> c.isDigit() }.take(9)) }
            }
        }
    }

    FormCard {
        if (state.isFarmer) {
            Field(t("National ID"), p.nationalId, keyboard = KeyboardType.Number, supporting = t("16 digits, as on your ID card.")) { v ->
                vm.updatePerson { it.copy(nationalId = v.filter { c -> c.isDigit() }.take(16)) }
            }
        }
        if (state.signedIn) {
            FormHeading(t("You"), t("Your name, phone and email come from your account."))
        } else {
            FormHeading(t("Full name"))
            Field(t("Family name"), p.lastName) { v -> vm.updatePerson { it.copy(lastName = v) } }
            Field(t("Given name(s)"), p.firstName) { v -> vm.updatePerson { it.copy(firstName = v) } }
        }
        if (state.isFarmer) {
            Text(t("Gender"), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = p.gender == "FEMALE", onClick = { vm.updatePerson { it.copy(gender = "FEMALE") } }, label = { Text(t("Female")) })
                FilterChip(selected = p.gender == "MALE", onClick = { vm.updatePerson { it.copy(gender = "MALE") } }, label = { Text(t("Male")) })
            }
            Field(
                t("Date of birth"),
                p.dateOfBirth,
                supporting = t("As on your national ID. You must be at least 16 years old.") + " (YYYY-MM-DD)",
            ) { v -> vm.updatePerson { it.copy(dateOfBirth = v) } }
            // The age, filled in from the date of birth (issue #75).
            rw.mworozi.mobile.domain.RegistrationValidation.ageYears(p.dateOfBirth, System.currentTimeMillis())?.let { age ->
                Text("${t("Age")}: $age ${t("years")}", fontSize = 13.sp, color = Muted)
            }
            Text(t("Highest level of education"), style = MaterialTheme.typography.labelLarge)
            if (state.educationOptions.isEmpty()) Text(t("Loading…"), style = MaterialTheme.typography.bodySmall)
            state.educationOptions.forEach { option ->
                RadioRow(selected = p.educationLevel == option.value, label = option.label) {
                    vm.updatePerson { it.copy(educationLevel = option.value) }
                }
            }
            FormHeading(t("Disability"), t("Used for inclusion statistics only."))
            YesNo(t("Do you live with a disability?"), p.hasDisability) { v -> vm.updatePerson { it.copy(hasDisability = v) } }
        }
        if (!state.signedIn) {
            Field(
                t("Email"),
                p.email,
                keyboard = KeyboardType.Email,
                supporting = t("You sign in with it. Your sign-in codes and approval come here."),
            ) { v -> vm.updatePerson { it.copy(email = v) } }
            Field(t("Phone number"), p.phone, keyboard = KeyboardType.Phone, supporting = "07X XXX XXXX") { v ->
                vm.updatePerson { it.copy(phone = v.filter { c -> c.isDigit() }.take(10)) }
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

    state.locateMessage?.let { Text(it, fontSize = 13.sp) }
    AreaSelectDialog(state, vm)

    state.sites.forEachIndexed { index, site ->
        FormCard {
            // As the web's farm card: its number and name, the name, the location and pin, the questions, the UPI.
            val unit = siteUnit(state)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${index + 1}",
                    fontSize = 12.sp,
                    color = Muted,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(site.name.ifBlank { "${unit.title} ${index + 1}" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Field(placeNameLabel(state), site.name, supporting = placeNamePlaceholder(state)) { v ->
                vm.updateSite(index) { it.copy(name = v) }
            }

            FormHeading(t("Location"), t("Down to the village, then pin it."))
            // The village is chosen level by level, as on the web. A GPS pin fills these selects too.
            VillageSelects(index, site, state.problems, vm)

            SecondaryButton(
                onClick = {
                    if (hasLocationPermission(context)) {
                        locate(index)
                    } else {
                        pendingSite = index
                        permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                },
            ) { Text(t("Use my current location"), fontSize = 14.sp) }
            // The map opens once a village is chosen (or a pin exists), as the design does.
            SecondaryButton(
                onClick = { vm.openMap(index) },
                enabled = site.village != null || site.latitude != null,
            ) { Text(t("Pin on map"), fontSize = 14.sp) }

            val lat = site.latitude
            val lng = site.longitude
            if (lat != null && lng != null) {
                Text("GPS: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}", fontSize = 12.sp, color = Muted)
            } else {
                Text(t("Pin the exact spot to save its coordinates."), fontSize = 12.sp, color = Muted)
            }
            Text(
                when {
                    site.village != null && site.villageIsExact -> "Village: ${site.village.name}"
                    site.village != null -> "Nearest village: ${site.village.name}"
                    else -> t("Village: found when the registration is sent")
                },
                fontSize = 12.sp,
                color = Muted,
            )


            state.questions
                .filter { RegistrationRules.isAsked(it, site.answers) }
                .forEach { question ->
                    // Poultry: chicks are chicken types only; other poultry is turkeys and ducks (as the design).
                    val chosenType = (site.answers["poultryType"] as? JsonPrimitive)?.content
                    val allowed = POULTRY_PRODUCTIONS[chosenType]
                    val shown = if (question.key == "productions" && allowed != null) {
                        question.copy(options = question.options.orEmpty().filter { it.value in allowed })
                    } else {
                        question
                    }
                    QuestionField(shown, site.answers[question.key]) { value ->
                        vm.setAnswer(index, question.key, value)
                        if (question.key == "poultryType") {
                            // Drop productions that no longer fit the new poultry type.
                            val fits = POULTRY_PRODUCTIONS[(value as? JsonPrimitive)?.content]
                            val current = (site.answers["productions"] as? JsonArray)
                                ?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
                            if (fits != null && current.any { it !in fits }) {
                                val kept = current.filter { it in fits }
                                vm.setAnswer(
                                    index,
                                    "productions",
                                    if (kept.isEmpty()) null else JsonArray(kept.map { JsonPrimitive(it) }),
                                )
                            }
                        }
                    }
                }

            // The card's one-line summary, and for piggery the occupancy under the numbers.
            pigOccupancy(site.answers)?.let { pct ->
                Text("${t("Occupancy now")}: $pct%", fontSize = 12.sp, color = Muted)
            }
            farmSummary(state.category?.code, site.answers)?.let { summary ->
                Text(summary, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = BrandText)
            }

            // The land title number, as the land registry writes it: 4/03/02/05/1187.
            val upiOk = RegistrationRules.upiOk(site.upi)
            Field(
                t("Land UPI (optional)"),
                site.upi,
                supporting = if (upiOk) t("From the land title, if registered.") else t("A UPI looks like 4/03/02/05/1187."),
            ) { v -> vm.updateSite(index) { it.copy(upi = v) } }

            if (state.sites.size > 1) {
                TextButton(onClick = { vm.removeSite(index) }) {
                    Text("${t("Remove")} ${site.name.ifBlank { "${unit.title} ${index + 1}" }}")
                }
            }
        }
    }

    SecondaryButton(onClick = vm::addSite, modifier = Modifier.fillMaxWidth()) {
        Text("+ ${t("Add another")} ${siteUnit(state).one}", fontSize = 14.sp)
    }

    val mapSite = state.mapSite
    if (mapSite != null && mapSite in state.sites.indices) {
        val site = state.sites[mapSite]
        MapPickerDialog(
            startLat = site.latitude,
            startLng = site.longitude,
            outline = state.outlines[mapSite],
            onUseCurrentLocation = {
                if (hasLocationPermission(context)) context.currentLocation()?.let { it.latitude to it.longitude } else null
            },
            onConfirm = { lat, lng ->
                vm.setSiteLocation(mapSite, lat, lng)
                vm.closeMap()
            },
            onDismiss = vm::closeMap,
            title = if (state.category?.code == "apiculture") t("Pin the apiary on the map") else t("Pin the farm on the map"),
        )
    }
}

@Composable
private fun QuestionField(question: QuestionDto, answer: JsonElement?, onChange: (JsonElement?) -> Unit) {
    // A grouped question carries its group, as the design and the web show it ("Layers · Number of poultry houses").
    val base = rw.mworozi.mobile.domain.QuestionGroups.fullLabel(question) { t(it) }
    val label = if (question.required) "$base *" else base
    when (question.type) {
        "number" -> {
            // "1,500" and "1 500" are the same whole number. Anything else is kept, and the box says what to type.
            val stored = (answer as? JsonPrimitive)?.content.orEmpty()
            val notWhole = stored.isNotBlank() && stored.replace(Regex("[\\s,]"), "").toLongOrNull() == null
            Field(
                label = label,
                value = stored,
                keyboard = KeyboardType.Number,
                supporting = if (notWhole) t("Enter a whole number, for example 120.") else question.hint,
                thousands = true,
            ) { text ->
                val digits = text.replace(Regex("[\\s,]"), "")
                onChange(
                    when {
                        text.isBlank() -> null
                        digits.toLongOrNull() != null -> JsonPrimitive(digits.toLong())
                        else -> JsonPrimitive(text)
                    },
                )
            }
        }

        "choice" -> {
            Text(label, style = MaterialTheme.typography.labelLarge)
            question.options.orEmpty().forEach { option ->
                RadioRow(
                    selected = (answer as? JsonPrimitive)?.content == option.value,
                    label = option.label,
                    description = option.hint,
                ) { onChange(JsonPrimitive(option.value)) }
            }
        }

        "multi" -> {
            Text(label, style = MaterialTheme.typography.labelLarge)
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
                    Text(option.label, modifier = Modifier.padding(start = 8.dp), fontSize = 14.sp)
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

/** The five village selects of a site. Each one opens only after the level above is chosen. */
@Composable
private fun VillageSelects(index: Int, site: SiteForm, problems: List<String>, vm: RegistrationViewModel) {
    val names = mapOf(
        "PROVINCE" to t("Province"),
        "DISTRICT" to t("District"),
        "SECTOR" to t("Sector"),
        "CELL" to t("Cell"),
        "VILLAGE" to t("Village"),
    )
    val waiting = mapOf(
        "DISTRICT" to t("Province first"),
        "SECTOR" to t("District first"),
        "CELL" to t("Sector first"),
        "VILLAGE" to t("Cell first"),
    )
    val errors = mapOf(
        "PROVINCE" to t("Choose the province."),
        "DISTRICT" to t("Choose the district."),
        "SECTOR" to t("Choose the sector."),
        "CELL" to t("Choose the cell."),
        "VILLAGE" to t("Choose the village."),
    )
    LEVEL_ORDER.forEachIndexed { i, level ->
        val parent = LEVEL_ORDER.getOrNull(i - 1)
        val enabled = parent == null || site.areas[parent] != null
        val chosen = site.areas[level]
        val shownError = if (enabled && chosen == null) {
            problems.firstOrNull { it.endsWith(errors.getValue(level)) }?.let { errors.getValue(level) }
        } else {
            null
        }
        SelectField(
            label = names.getValue(level),
            value = chosen?.name.orEmpty(),
            placeholder = if (enabled) t("Choose") else waiting.getValue(level),
            enabled = enabled,
            error = shownError,
            onClick = { vm.openSelect(index, level) },
        )
    }
}

/** A read-only field that opens its list. Disabled (and greyed) until the level above is chosen. */
@Composable
private fun SelectField(
    label: String,
    value: String,
    placeholder: String,
    enabled: Boolean,
    error: String?,
    onClick: () -> Unit,
) {
    val borderColor = when {
        error != null -> MaterialTheme.colorScheme.error
        enabled -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (enabled) MaterialTheme.colorScheme.onSurface else Muted)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(1.dp, borderColor, FieldShape)
                .clip(FieldShape)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                value.ifEmpty { if (enabled) t("Choose") else placeholder },
                fontSize = 14.sp,
                color = if (value.isEmpty()) Muted else MaterialTheme.colorScheme.onSurface,
            )
            Text("▾", fontSize = 14.sp, color = Muted)
        }
        error?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
}

/** The list behind an open village select: sorted A–Z, with a search box above 6 items. */
@Composable
private fun AreaSelectDialog(state: RegistrationUiState, vm: RegistrationViewModel) {
    val select = state.openSelect ?: return
    val options = state.levelOptions["${select.site}/${select.level}"].orEmpty()
    val sorted = remember(options) { options.sortedBy { it.name.lowercase() } }
    var query by remember(select) { mutableStateOf("") }
    val shown = if (query.isBlank()) sorted else sorted.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val title = when (select.level) {
        "PROVINCE" -> t("Province")
        "DISTRICT" -> t("District")
        "SECTOR" -> t("Sector")
        "CELL" -> t("Cell")
        else -> t("Village")
    }
    AlertDialog(
        onDismissRequest = vm::closeSelect,
        confirmButton = { TextButton(onClick = vm::closeSelect) { Text(t("Cancel")) } },
        title = { Text(title) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (sorted.size > 6) FormField(label = t("Search"), value = query, onChange = { query = it })
                if (state.loadingSelect) Text(t("Loading…"), fontSize = 13.sp, color = Muted)
                shown.forEach { area ->
                    TextButton(onClick = { vm.pickArea(select.site, select.level, area) }, modifier = Modifier.fillMaxWidth()) {
                        Text(area.name, fontSize = 14.sp, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (!state.loadingSelect && options.isEmpty()) Text(t("Nothing to choose here."), fontSize = 13.sp, color = Muted)
                if (!state.loadingSelect && options.isNotEmpty() && shown.isEmpty()) Text(t("No results."), fontSize = 13.sp, color = Muted)
            }
        },
    )
}

// ---- Step 4 ----

@Composable
private fun ReviewStep(state: RegistrationUiState, vm: RegistrationViewModel) {
    val p = state.person
    val m = state.membership
    val unit = siteUnit(state)
    fun dash(value: String?) = value?.trim()?.takeIf { it.isNotEmpty() } ?: "—"
    fun yesNo(value: Boolean?) = when (value) { true -> t("Yes"); false -> t("No"); null -> "—" }
    val associationName = state.associations.firstOrNull { it.code == m.associationCode }?.name
    val approver = if (m.isMember == true) associationName ?: t("your association") else "RAB"

    // As the web's review: one card per part, each with Change.
    ReviewCard(t("Category and role"), onChange = { vm.goTo(Step.ROLE) }) {
        DetailRow(t("Category"), dash(state.category?.name))
        DetailRow(t("Role"), dash(state.role?.title))
        DetailRow(t("Approved by"), if (m.isMember != null) approver else "—")
    }
    ReviewCard(t("About you"), onChange = { vm.goTo(Step.ABOUT) }) {
        if (!state.signedIn) DetailRow(t("Name"), dash(listOf(p.lastName, p.firstName).filter { it.isNotBlank() }.joinToString(" ")))
        if (state.isFarmer) {
            DetailRow(t("National ID"), dash(p.nationalId))
            DetailRow(t("Gender"), when (p.gender) { "FEMALE" -> t("Female"); "MALE" -> t("Male"); else -> "—" })
            DetailRow(t("Date of birth"), dash(p.dateOfBirth))
            DetailRow(t("Education"), dash(state.educationOptions.firstOrNull { it.value == p.educationLevel }?.label))
            DetailRow(t("Disability"), yesNo(p.hasDisability))
        }
        if (!state.signedIn) {
            DetailRow(t("Phone"), dash(p.phone))
            DetailRow(t("Email"), dash(p.email))
        }
        DetailRow(
            t("Association"),
            if (m.isMember == true) {
                listOfNotNull(associationName, m.memberId.trim().takeIf { it.isNotEmpty() }?.let { "${t("member")} $it" })
                    .joinToString(" · ").ifEmpty { "—" }
            } else yesNo(m.isMember),
        )
        DetailRow(t("RDB registration"), if (m.rdbRegistered == true) "${t("Yes")} · TIN ${m.tin}" else yesNo(m.rdbRegistered))
    }
    state.sites.forEachIndexed { i, site ->
        ReviewCard(site.name.ifBlank { "${unit.title} ${i + 1}" }, onChange = { vm.goTo(Step.SITES) }) {
            val area = { level: String -> site.areas[level]?.name }
            DetailRow(
                t("Location"),
                dash(
                    listOfNotNull(area("VILLAGE"), area("CELL"), area("SECTOR"), area("DISTRICT")?.let { "$it ${t("District")}" })
                        .joinToString(", "),
                ),
            )
            DetailRow(
                "GPS",
                if (site.latitude != null && site.longitude != null) "%.5f, %.5f".format(site.latitude, site.longitude) else "—",
            )
            state.questions.filter { RegistrationRules.isAsked(it, site.answers) }.forEach { q ->
                DetailRow(
                    rw.mworozi.mobile.domain.QuestionGroups.fullLabel(q) { t(it) },
                    rw.mworozi.mobile.domain.QuestionGroups.answerText(q, site.answers[q.key]),
                )
            }
            DetailRow(t("Land UPI"), dash(site.upi))
        }
    }

    if (state.supportsDataManagers) {
        FormHeading(
            t("Data managers (optional)"),
            t("People who record for you, such as a family member or a hired helper. They get an email invitation to sign in."),
        )
        state.helpers.forEachIndexed { index, helper ->
            FormCard {
                Text(tf("Data manager %1\$d", index + 1), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Field(t("Name"), helper.name) { v -> vm.updateHelper(index) { it.copy(name = v) } }
                Field(t("Phone (07…)"), helper.phone, keyboard = KeyboardType.Phone, supporting = t("10 digits, e.g. 0787358142")) { v ->
                    vm.updateHelper(index) { it.copy(phone = v.filter { c -> c.isDigit() }.take(10)) }
                }
                Field(t("Email"), helper.email, keyboard = KeyboardType.Email) { v -> vm.updateHelper(index) { it.copy(email = v) } }
                Text(t("Relationship"), style = MaterialTheme.typography.labelLarge)
                RELATIONSHIP_LABELS.forEach { (value, label) ->
                    RadioRow(selected = helper.relationship == value, label = label) {
                        vm.updateHelper(index) { it.copy(relationship = value) }
                    }
                }
                Text(t("What they can record"), style = MaterialTheme.typography.labelLarge)
                DATA_MANAGER_ACCESS[state.category?.code].orEmpty().forEach { (value, label) ->
                    RadioRow(selected = helper.access == value, label = label) { vm.updateHelper(index) { it.copy(access = value) } }
                }
                if (state.sites.size > 1) {
                    Text(t("Sites they record for (none ticked: all of them)"), style = MaterialTheme.typography.labelLarge)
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
                            Text(site.name.ifBlank { tf("Site %1\$d", siteIndex + 1) }, fontSize = 14.sp)
                        }
                    }
                }
                TextButton(onClick = { vm.removeHelper(index) }) { Text(t("Remove this data manager")) }
            }
        }
        SecondaryButton(onClick = vm::addHelper, modifier = Modifier.fillMaxWidth()) { Text(t("Add a data manager"), fontSize = 14.sp) }
    }

    // The password is chosen here, as on the web: with the email, it is how the person signs in.
    if (!state.signedIn) {
        FormCard {
            FormHeading(
                t("Choose a password"),
                tf(
                    "Sign in with %1\$s and this password to follow your registration while it is reviewed, and to use mworozi once it is approved.",
                    p.email.trim().ifEmpty { t("your email") },
                ),
            )
            Field(
                label = t("Password"),
                value = p.password,
                password = true,
                supporting = t("At least 12 characters, with letters and a number. Does not contain your name."),
            ) { v -> vm.updatePerson { it.copy(password = v) } }
            Field(label = t("Type it again"), value = p.passwordAgain, password = true) { v ->
                vm.updatePerson { it.copy(passwordAgain = v) }
            }
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .clickable { vm.setDeclaration(!state.declaration) }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = state.declaration, onCheckedChange = { vm.setDeclaration(it) })
        Text(
            "I confirm this information is correct, and agree that it is processed under mworozi’s privacy notice to deliver services to me.",
            fontSize = 13.sp,
        )
    }
    Text(t("Saved on this phone first, and sent as soon as there is a connection."), fontSize = 12.sp, color = Muted)
    SecondaryButton(onClick = vm::saveForLater, modifier = Modifier.fillMaxWidth()) { Text(t("Save and finish later"), fontSize = 14.sp) }
}

/** One part of the review, as the web's ReviewCard: a title with Change, then label and value rows. */
@Composable
private fun ReviewCard(title: String, onChange: () -> Unit, content: @Composable () -> Unit) {
    SectionCard {
        Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onChange) { Text(t("Change"), fontSize = 13.sp, color = BrandText) }
            }
            content()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, fontSize = 13.sp, color = Muted, modifier = Modifier.weight(0.45f))
        Text(value, fontSize = 13.sp, modifier = Modifier.weight(0.55f))
    }
}

// ---- Small building blocks ----

/**
 * One choice as the design shows it: a small tile with the first letter, the name and a line of description,
 * and a radio on the right. The selected row has a thicker brand border.
 */
@Composable
private fun ChoiceRow(
    selected: Boolean,
    title: String,
    description: String?,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
            .background(Color.White, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let {
            Box(
                Modifier
                    .size(36.dp)
                    .background(Color(0xFFFAFAFA), RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                it()
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            description?.let { Text(it, fontSize = 12.sp, color = Muted) }
        }
        RadioButton(selected = selected, onClick = null)
    }
}

/** A bordered white card that holds one block of a step. */
@Composable
private fun FormCard(content: @Composable () -> Unit) {
    SectionCard {
        Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    supporting: String? = null,
    thousands: Boolean = false,
    onChange: (String) -> Unit,
) {
    FormField(
        label = label,
        value = value,
        onChange = onChange,
        keyboard = keyboard,
        password = password,
        supporting = supporting,
        thousands = thousands,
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
            Text(label, fontSize = 14.sp)
            description?.let { Text(it, fontSize = 12.sp, color = Muted) }
        }
    }
}

@Composable
private fun YesNo(question: String, value: Boolean?, onChange: (Boolean) -> Unit) {
    Text(question, fontSize = 13.sp)
    // Two compact choices side by side, so each answer is one tap.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = value == true, onClick = { onChange(true) }, label = { Text(t("Yes")) })
        FilterChip(selected = value == false, onClick = { onChange(false) }, label = { Text(t("No")) })
    }
}

/**
 * The member check under the membership number, as the design: find the member, then enter the code that was emailed
 * to them. Once it is right the number shows as verified, and the registration is saved with that proof.
 */
@Composable
private fun MemberCheck(state: RegistrationUiState, vm: RegistrationViewModel) {
    val mc = state.memberCheck
    val number = state.membership.memberId.trim().uppercase()
    val verified = mc.token != null && mc.number == number
    val pending = mc.sentTo != null && mc.number == number && !verified
    when {
        verified -> Text(
            "${t("Member verified")}${mc.name?.let { ": $it" }.orEmpty()}",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = SuccessText,
        )
        pending -> {
            Text(
                "${t("Member found")}: ${mc.name.orEmpty()}. ${t("A code was emailed to")} ${mc.sentTo}.",
                fontSize = 12.sp,
                color = Muted,
            )
            Field(t("Code from the email"), mc.code, keyboard = KeyboardType.Number) { vm.onMemberCode(it) }
            PrimaryButton(onClick = vm::confirmMember, enabled = !mc.busy, modifier = Modifier.fillMaxWidth()) {
                Text(t("Verify member"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        else -> SecondaryButton(onClick = vm::findMember, enabled = !mc.busy, modifier = Modifier.fillMaxWidth()) {
            Text(t("Find member"), fontSize = 14.sp)
        }
    }
    // Once verified, the status line above says so; the message would repeat it.
    if (!verified) mc.message?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
}

private fun hasLocationPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
