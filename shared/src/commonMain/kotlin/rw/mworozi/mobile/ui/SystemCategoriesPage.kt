package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.net.AuthMeDto
import rw.mworozi.mobile.net.SystemCategoryDto
import rw.mworozi.mobile.net.SystemCategoryRoleDto
import rw.mworozi.mobile.net.SystemTranslationDto
import rw.mworozi.mobile.net.SystemUpdateCategoryDto
import rw.mworozi.mobile.net.SystemUpdateRoleDto
import rw.mworozi.mobile.net.deleteSystemCategory
import rw.mworozi.mobile.net.deleteSystemCategoryRole
import rw.mworozi.mobile.net.systemCategories
import rw.mworozi.mobile.net.updateSystemCategory
import rw.mworozi.mobile.net.updateSystemCategoryRole

// The web's "Value Chain Actors & Categories" page (categories-page.tsx, edit-category-dialog.tsx): the value chains
// people register in and the roles (actors) in each. Edit a name and description, in English and the other languages
// registration is shown in; turn on or off; delete one nothing uses. The web has no page for the dropdown lists
// (admin/options), so neither has the app.

/** The other languages registration is shown in, as the web's OPTION_LANGUAGES. */
private val TRANSLATION_LANGUAGES = listOf("rw" to "Kinyarwanda", "fr" to "French")

/** A category, or one of its roles, being edited or deleted. */
private data class SystemCategoryTarget(val category: SystemCategoryDto, val role: SystemCategoryRoleDto? = null) {
    val name: String get() = role?.title ?: category.name
    val active: Boolean get() = role?.active ?: category.active
}

private data class SystemLabelEditor(
    val target: SystemCategoryTarget,
    val label: String,
    val description: String,
    /** Name and description by language code. */
    val translations: Map<String, Pair<String, String>>,
)

/** Why a category or role cannot be deleted ("Used by 3 registrations"), or null when nothing uses it. */
private fun inUse(target: SystemCategoryTarget): String? {
    val uses = mutableListOf<String>()
    val role = target.role
    if (role == null) {
        val registrations = target.category.roles.sumOf { it.registrations }
        if (target.category.associations > 0) uses += systemCount(target.category.associations, "association", "associations")
        if (registrations > 0) uses += systemCount(registrations, "registration", "registrations")
        if (target.category.drafts > 0) uses += systemCount(target.category.drafts, "saved registration", "saved registrations")
    } else {
        if (role.registrations > 0) uses += systemCount(role.registrations, "registration", "registrations")
        if (role.drafts > 0) uses += systemCount(role.drafts, "saved registration", "saved registrations")
    }
    return if (uses.isEmpty()) null else "Used by ${uses.joinToString(", ")}"
}

private fun translatedNames(translations: Map<String, SystemTranslationDto>): String =
    TRANSLATION_LANGUAGES.mapNotNull { (code, language) ->
        translations[code]?.name?.takeIf { it.isNotBlank() }?.let { "$language: $it" }
    }.joinToString(" · ")

@Composable
internal fun SystemCategoriesPage(context: AdminContext, me: AuthMeDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val load = rememberAdminLoad(context, "system.categories", ListSerializer(SystemCategoryDto.serializer())) {
        context.api.systemCategories()
    }
    val writer = rememberSystemWriter(context)
    val canChange = me.access != "VIEWER"
    var tab by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<SystemLabelEditor?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<SystemConfirmRequest?>(null) }
    var blocked by remember { mutableStateOf<Pair<String, String>?>(null) }
    val state = load.state
    val categories = state.value.orEmpty()
    val selected = categories.firstOrNull { it.code == tab } ?: categories.firstOrNull()

    fun setActive(target: SystemCategoryTarget, active: Boolean) {
        writer.run("${target.name} could not be changed.") {
            val role = target.role
            if (role == null) context.api.updateSystemCategory(target.category.code, SystemUpdateCategoryDto(active = active))
            else context.api.updateSystemCategoryRole(target.category.code, role.code, SystemUpdateRoleDto(active = active))
            load.load()
            if (active) "${target.name} turned on." else "${target.name} turned off. Nobody can choose it when registering."
        }
    }

    fun edit(target: SystemCategoryTarget) {
        writer.clear()
        problem = null
        val translations = target.role?.translations ?: target.category.translations
        editor = SystemLabelEditor(
            target = target,
            label = target.name,
            description = target.role?.description ?: target.category.description,
            translations = TRANSLATION_LANGUAGES.associate { (code, _) ->
                code to (translations[code]?.name.orEmpty() to translations[code]?.description.orEmpty())
            },
        )
    }

    fun delete(target: SystemCategoryTarget) {
        writer.clear()
        val reason = inUse(target)
        val role = target.role
        if (reason != null) {
            // In use: registrations need it. Offer turning it off instead, as the web does.
            if (target.active) {
                confirm = SystemConfirmRequest(
                    title = "${target.name} cannot be deleted",
                    text = "$reason, and their records need it. Turn it off instead: nobody can choose it any more, and nothing is lost.",
                    confirm = "Turn off instead",
                    failure = "${target.name} could not be turned off.",
                ) {
                    if (role == null) context.api.updateSystemCategory(target.category.code, SystemUpdateCategoryDto(active = false))
                    else context.api.updateSystemCategoryRole(target.category.code, role.code, SystemUpdateRoleDto(active = false))
                    load.load()
                    "${target.name} turned off."
                }
            } else {
                blocked = "${target.name} cannot be deleted" to "$reason, and their records need it. It is already turned off: nobody can choose it."
            }
            return
        }
        confirm = SystemConfirmRequest(
            title = "Delete ${target.name}?",
            text = when {
                role != null -> "${target.name} is removed from ${target.category.name} for good. Nobody uses it."
                target.category.roles.size == 1 -> "${target.name} and its role are removed for good. Nobody uses them."
                target.category.roles.isNotEmpty() -> "${target.name} and its ${target.category.roles.size} roles are removed for good. Nobody uses them."
                else -> "${target.name} is removed for good. Nobody uses it."
            },
            confirm = "Delete",
            failure = "${target.name} could not be deleted.",
            afterDone = { if (role == null) tab = null },
        ) {
            if (role == null) context.api.deleteSystemCategory(target.category.code)
            else context.api.deleteSystemCategoryRole(target.category.code, role.code)
            load.load()
            "${target.name} deleted."
        }
    }

    fun save(current: SystemLabelEditor) {
        val label = current.label.trim()
        val description = current.description.trim()
        problem = when {
            label.isEmpty() -> "Enter a name."
            label.length > 100 -> "Keep the name under 100 characters."
            description.isEmpty() -> "Enter a short description."
            description.length > 300 -> "Keep the description under 300 characters."
            current.translations.values.any { it.first.trim().length > 100 } -> "Keep each translated name under 100 characters."
            current.translations.values.any { it.second.trim().length > 300 } -> "Keep each translated description under 300 characters."
            else -> null
        }
        if (problem != null) return
        // The server replaces the translations kept; an empty name or description is removed.
        val translations = current.translations.mapValues { (_, value) -> SystemTranslationDto(value.first.trim(), value.second.trim()) }
        val target = current.target
        val role = target.role
        writer.run("$label could not be saved.", onDone = { editor = null }) {
            if (role == null) {
                context.api.updateSystemCategory(target.category.code, SystemUpdateCategoryDto(name = label, description = description, translations = translations))
            } else {
                context.api.updateSystemCategoryRole(target.category.code, role.code, SystemUpdateRoleDto(title = label, description = description, translations = translations))
            }
            load.load()
            "$label saved. Registration shows the change straight away."
        }
    }

    AdminList {
        item { SystemTopBar(onBack, state.loading) { scope.launch { load.load() } } }
        item {
            ScreenTitle(
                "Value chains & actors",
                "The value chains farmers and businesses register in, and the roles within each. Names and descriptions are what people see on the first registration step.",
            )
        }
        item { SystemWriterNote(writer) }
        item { SystemLoadNote(state) }
        if (state.value != null && categories.isEmpty()) item { MutedText("No value chain yet.") }
        if (selected != null) {
            item {
                SystemChoiceChips(
                    options = categories.map { c -> c.code to (c.name + (if (c.active) "" else " (off)") + " · ${c.roles.size}") },
                    selected = selected.code,
                    onSelect = { tab = it },
                )
            }
            item {
                val roles = categories.flatMap { it.roles }
                MutedText(
                    "${categories.count { it.active }} of ${categories.size} value chains and " +
                        "${roles.count { it.active }} of ${roles.size} roles turned on",
                )
            }
            item {
                val self = SystemCategoryTarget(selected)
                AdminCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selected.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AdminInk, modifier = Modifier.weight(1f))
                        if (selected.active) StatusChip("Active", ChipKind.OK) else StatusChip("Turned off", ChipKind.NEUTRAL)
                    }
                    if (selected.description.isNotBlank()) Text(selected.description, fontSize = 14.sp, color = AdminInk)
                    translatedNames(selected.translations).takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    MutedText(
                        listOf(
                            systemCount(selected.associations, "association", "associations"),
                            systemCount(selected.roles.sumOf { it.registrations }, "registration", "registrations"),
                        ).joinToString(" · "),
                    )
                    if (!selected.active) {
                        Text(
                            "This value chain is turned off: nobody can register in it, whatever its roles are set to.",
                            fontSize = 13.sp,
                            color = SystemDanger,
                        )
                    }
                    if (canChange) {
                        SystemButtonRow {
                            SecondaryButton("Edit", enabled = !writer.busy) { edit(self) }
                            SecondaryButton(if (selected.active) "Turn off" else "Turn on", enabled = !writer.busy) { setActive(self, !selected.active) }
                            SystemDangerButton("Delete", enabled = !writer.busy) { delete(self) }
                        }
                    }
                }
            }
            item { SectionTitle("Roles", "What someone does in ${selected.name}.") }
            if (selected.roles.isEmpty()) item { MutedText("No role in this value chain.") }
            items(selected.roles, key = { "${selected.code}/${it.code}" }) { role ->
                val target = SystemCategoryTarget(selected, role)
                AdminCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(role.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AdminInk, modifier = Modifier.weight(1f))
                        if (role.active) StatusChip("Active", ChipKind.OK) else StatusChip("Turned off", ChipKind.NEUTRAL)
                    }
                    if (role.description.isNotBlank()) MutedText(role.description)
                    translatedNames(role.translations).takeIf { it.isNotBlank() }?.let { MutedText(it) }
                    LabelValue("Type", if (role.type == "FARMER") "Farmer" else if (role.type == "BUSINESS") "Business" else role.type)
                    LabelValue(
                        "Registrations",
                        role.registrations.toString() + if (role.drafts > 0) " (+ ${role.drafts} saved to finish later)" else "",
                    )
                    if (canChange) {
                        SystemButtonRow {
                            SecondaryButton("Update", enabled = !writer.busy) { edit(target) }
                            SecondaryButton(if (role.active) "Turn off" else "Turn on", enabled = !writer.busy) { setActive(target, !role.active) }
                            SystemDangerButton("Delete role", enabled = !writer.busy) { delete(target) }
                        }
                    }
                }
            }
        }
    }

    SystemConfirmHost(confirm, writer) { confirm = null }

    blocked?.let { (title, text) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AdminInk) },
            text = { Text(text, fontSize = 14.sp, color = AdminInk) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { blocked = null }) { Text("Close", color = AdminBlue) } },
        )
    }

    editor?.let { current ->
        val isRole = current.target.role != null
        SystemFormDialog(
            title = if (isRole) "Edit role · ${current.target.category.name}" else "Edit value chain",
            intro = "Farmers see this on the first registration step, in the language they choose. Without a translation they see the English. Saved registrations are not affected.",
            submit = "Save",
            busy = writer.busy,
            error = problem ?: writer.error,
            onSubmit = { save(current) },
            onDismiss = { writer.error = null; editor = null },
        ) {
            SystemField(if (isRole) "Role title" else "Value chain name", current.label, enabled = !writer.busy) {
                editor = current.copy(label = it.take(100))
            }
            SystemField(
                "Description",
                current.description,
                enabled = !writer.busy,
                singleLine = false,
                hint = "One short line, e.g. \"I keep pigs for breeding or meat\".",
            ) { editor = current.copy(description = it.take(300)) }
            TRANSLATION_LANGUAGES.forEach { (code, language) ->
                val (name, description) = current.translations[code] ?: ("" to "")
                Text(language, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AdminInk)
                SystemField("${if (isRole) "Role title" else "Name"} (optional)", name, enabled = !writer.busy) {
                    editor = current.copy(translations = current.translations + (code to (it.take(100) to description)))
                }
                SystemField("Description (optional)", description, enabled = !writer.busy, singleLine = false) {
                    editor = current.copy(translations = current.translations + (code to (name to it.take(300))))
                }
            }
        }
    }
}
