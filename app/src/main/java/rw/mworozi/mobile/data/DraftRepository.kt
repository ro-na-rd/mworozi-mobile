package rw.mworozi.mobile.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import rw.mworozi.mobile.net.AdminAreaDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.OpenDraftDto
import rw.mworozi.mobile.net.SaveDraftDto
import rw.mworozi.mobile.ui.HelperForm
import rw.mworozi.mobile.ui.MembershipForm
import rw.mworozi.mobile.ui.PersonForm
import rw.mworozi.mobile.ui.RegistrationUiState
import rw.mworozi.mobile.ui.SiteForm
import rw.mworozi.mobile.ui.Step

/** A saved registration, read back into the wizard's own state. Category and role are kept by code. */
data class RestoredDraft(
    val category: String?,
    val role: String?,
    val step: Step,
    val person: PersonForm,
    val membership: MembershipForm,
    val sites: List<SiteForm>,
    val helpers: List<HelperForm>,
    val declaration: Boolean,
)

/**
 * Saving a registration to finish later, on the server, in the web's own format. Passwords are never saved.
 * A draft saved here opens on the web, and one saved on the web opens here.
 */
class DraftRepository(private val api: MworoziApi, private val json: Json) {

    /** Saves the form. A new person's first save carries the email and password they will come back with. */
    suspend fun save(state: RegistrationUiState, step: Step, credentials: Pair<String, String>?) {
        val data = toWebData(state, step)
        api.saveDraft(
            SaveDraftDto(
                data = data,
                email = credentials?.first,
                password = credentials?.second,
            ),
        )
    }

    /** The registration this signed-in person saved, or null when there is none. */
    suspend fun loadMine(): RestoredDraft? = parse(api.myDraft().body()?.string())

    /** Opens a registration saved by a new person. Throws on a wrong email or password. */
    suspend fun open(email: String, password: String): RestoredDraft? =
        parse(api.openDraft(OpenDraftDto(email.trim(), password)).body()?.string())

    suspend fun discardMine() {
        api.discardMyDraft()
    }

    private fun parse(text: String?): RestoredDraft? {
        if (text.isNullOrBlank() || text.trim() == "\"\"") return null
        val root = json.parseToJsonElement(text).jsonObject
        val data = root["data"]?.jsonObject ?: return null
        return fromWebData(data)
    }

    // ---- Mobile -> web ----

    fun toWebData(state: RegistrationUiState, step: Step): JsonObject = buildJsonObject {
        put(
            "values",
            buildJsonObject {
                put("category", state.category?.code)
                put("actor", state.role?.code)
                put(
                    "about",
                    buildJsonObject {
                        put("member", yesNo(state.membership.isMember))
                        put("association", state.membership.associationCode)
                        put("otherAssociation", "")
                        put("memberId", state.membership.memberId)
                        put("rdb", yesNo(state.membership.rdbRegistered))
                        put("tin", state.membership.tin)
                        put("nationalId", state.person.nationalId)
                        put("lastName", state.person.lastName)
                        put("firstName", state.person.firstName)
                        put("gender", when (state.person.gender) { "FEMALE" -> "Female"; "MALE" -> "Male"; else -> null })
                        put("dateOfBirth", state.person.dateOfBirth)
                        put("education", state.person.educationLevel.orEmpty())
                        put("disability", yesNo(state.person.hasDisability))
                        put("phone", state.person.phone)
                        put("email", state.person.email)
                    },
                )
                put(
                    "farms",
                    buildJsonArray {
                        state.sites.forEach { site ->
                            add(
                                buildJsonObject {
                                    put("name", site.name)
                                    put("province", "")
                                    put("district", "")
                                    put("sector", "")
                                    put("cell", "")
                                    put("village", site.village?.name.orEmpty())
                                    put(
                                        "areaIds",
                                        buildJsonObject {
                                            number("province", null)
                                            number("district", null)
                                            number("sector", null)
                                            number("cell", null)
                                            number("village", site.village?.id)
                                        },
                                    )
                                    put("upi", site.upi)
                                    number("lat", site.latitude)
                                    number("lng", site.longitude)
                                    put("pinned", site.latitude != null && site.longitude != null)
                                    put(
                                        "answers",
                                        buildJsonObject {
                                            site.answers.forEach { (key, value) -> put(key, answerToWeb(value)) }
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
                put(
                    "helpers",
                    buildJsonArray {
                        state.helpers.forEach { h ->
                            add(
                                buildJsonObject {
                                    put("name", h.name)
                                    put("phone", h.phone)
                                    put("email", h.email)
                                    put("relationship", h.relationship)
                                    put("access", h.access)
                                    put("sites", JsonArray(h.sites.sorted().map { JsonPrimitive(it) }))
                                },
                            )
                        }
                    },
                )
                put("account", buildJsonObject { put("password", ""); put("confirm", "") })
                put("declaration", state.declaration)
            },
        )
        put("flow", buildJsonObject { put("step", webStep(step)); put("maxStepIndex", step.ordinal) })
    }

    // ---- Web -> mobile ----

    fun fromWebData(data: JsonObject): RestoredDraft {
        val values = data["values"]?.jsonObject ?: JsonObject(emptyMap())
        val about = values["about"]?.jsonObject ?: JsonObject(emptyMap())
        val step = when (data["flow"]?.jsonObject?.get("step")?.jsonPrimitive?.contentOrNull) {
            "about" -> Step.ABOUT
            "farms" -> Step.SITES
            "review" -> Step.REVIEW
            else -> Step.ROLE
        }
        return RestoredDraft(
            category = values.text("category"),
            role = values.text("actor"),
            step = step,
            person = PersonForm(
                firstName = about.text("firstName").orEmpty(),
                lastName = about.text("lastName").orEmpty(),
                phone = about.text("phone").orEmpty(),
                email = about.text("email").orEmpty(),
                password = "",
                nationalId = about.text("nationalId").orEmpty(),
                gender = when (about.text("gender")) { "Female" -> "FEMALE"; "Male" -> "MALE"; else -> null },
                dateOfBirth = about.text("dateOfBirth").orEmpty(),
                educationLevel = about.text("education")?.takeIf { it.isNotBlank() },
                hasDisability = about["disability"]?.jsonPrimitive?.booleanOrNull ?: about.text("disability")?.let { it == "Yes" },
            ),
            membership = MembershipForm(
                isMember = about.text("member")?.let { it == "Yes" },
                associationCode = about.text("association").orEmpty(),
                memberId = about.text("memberId").orEmpty(),
                rdbRegistered = about.text("rdb")?.let { it == "Yes" },
                tin = about.text("tin").orEmpty(),
            ),
            sites = values["farms"]?.jsonArray.orEmpty().map { element ->
                val farm = element.jsonObject
                val areaIds = farm["areaIds"]?.jsonObject
                val villageId = areaIds?.int("village")
                val villageName = farm.text("village").orEmpty()
                SiteForm(
                    name = farm.text("name").orEmpty(),
                    latitude = farm.double("lat"),
                    longitude = farm.double("lng"),
                    village = if (villageId != null && villageName.isNotBlank()) {
                        AdminAreaDto(id = villageId, name = villageName, level = "VILLAGE")
                    } else {
                        null
                    },
                    villageIsExact = false,
                    upi = farm.text("upi").orEmpty(),
                    answers = farm["answers"]?.jsonObject.orEmpty().mapValues { (_, v) -> answerFromWeb(v) },
                )
            }.ifEmpty { listOf(SiteForm()) },
            helpers = values["helpers"]?.jsonArray.orEmpty().map { element ->
                val h = element.jsonObject
                HelperForm(
                    name = h.text("name").orEmpty(),
                    phone = h.text("phone").orEmpty(),
                    email = h.text("email").orEmpty(),
                    relationship = h.text("relationship") ?: "HIRED_HELPER",
                    access = h.text("access").orEmpty(),
                    sites = h["sites"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.intOrNull }.toSet(),
                )
            },
            declaration = values["declaration"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
    }

    // ---- helpers ----

    private fun yesNo(value: Boolean?): String? = when (value) {
        true -> "Yes"
        false -> "No"
        null -> null
    }

    private fun webStep(step: Step): String = when (step) {
        Step.ROLE -> "role"
        Step.ABOUT -> "about"
        Step.SITES -> "farms"
        Step.REVIEW -> "review"
    }

    /** Answers are kept as text, numbers or lists of option values, as the web stores them. */
    private fun answerToWeb(value: JsonElement): JsonElement = when (value) {
        is JsonArray -> JsonArray(value.map { JsonPrimitive((it as? JsonPrimitive)?.contentOrNull.orEmpty()) })
        is JsonPrimitive -> JsonPrimitive(value.contentOrNull.orEmpty())
        else -> JsonNull
    }

    private fun answerFromWeb(value: JsonElement): JsonElement = when (value) {
        is JsonArray -> JsonArray(value.map { JsonPrimitive(it.jsonPrimitive.content) })
        is JsonPrimitive -> {
            val text = value.contentOrNull.orEmpty()
            when {
                text.isBlank() -> JsonNull
                text.toLongOrNull() != null -> JsonPrimitive(text.toLong())
                text.toDoubleOrNull() != null -> JsonPrimitive(text.toDouble())
                else -> JsonPrimitive(text)
            }
        }
        else -> JsonNull
    }

    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.double(key: String): Double? = this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObjectBuilder.number(key: String, value: Number?) {
        put(key, value?.let { JsonPrimitive(it) } ?: JsonNull)
    }
}
