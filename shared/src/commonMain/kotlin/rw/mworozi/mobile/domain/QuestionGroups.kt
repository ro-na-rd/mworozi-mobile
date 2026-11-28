package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.net.QuestionDto

/**
 * The names of the groups some farm questions belong to (a poultry production type, a hive type), as the web and the
 * design show them: "Layers · Number of poultry houses", "Modern beehives · In use now (colonised)". Without the group,
 * a farmer with layers and broilers would see "Number of poultry houses" twice and could not tell which is which.
 */
object QuestionGroups {
    private val names = mapOf(
        "modern" to "Modern beehives",
        "traditional" to "Traditional beehives",
        "layer" to "Layers",
        "broiler" to "Broilers",
        "dual" to "Dual-purpose birds",
        "indigenous" to "Indigenous chickens",
        "turkey" to "Turkeys",
        "duck" to "Ducks",
        "breeder" to "Breeding",
        "meat" to "Fattening",
    )

    /** The group's name, e.g. "Layers" for "layer"; null for a question without a group. */
    fun name(group: String?): String? = group?.let { names[it] ?: it }

    /** The question's label with its group in front, e.g. "Layers · Number of poultry houses". */
    fun fullLabel(question: QuestionDto, translate: (String) -> String = { it }): String =
        name(question.group)?.let { "${translate(it)} · ${question.label}" } ?: question.label

    /**
     * An answer as the review shows it: option labels for a choice ("Modern, Traditional"), a whole number with
     * thousands separators ("1,200"), the text otherwise; "—" when there is no answer (as the web's review).
     */
    fun answerText(question: QuestionDto, answer: JsonElement?): String {
        val values = when (answer) {
            is JsonArray -> answer.mapNotNull { (it as? JsonPrimitive)?.content }
            is JsonPrimitive -> listOf(answer.content)
            else -> emptyList()
        }.filter { it.isNotBlank() }
        if (values.isEmpty()) return "—"
        if (question.type == "number") {
            val n = values.first().replace(Regex("[\\s,]"), "").toLongOrNull() ?: return values.first()
            return n.toString().reversed().chunked(3).joinToString(",").reversed()
        }
        return values.joinToString(", ") { v -> question.options?.firstOrNull { it.value == v }?.label ?: v }
    }
}
