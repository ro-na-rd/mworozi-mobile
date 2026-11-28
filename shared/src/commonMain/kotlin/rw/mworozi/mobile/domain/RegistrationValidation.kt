package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.net.QuestionDto

/** Platform-independent validation shared by Android and iOS registration forms. */
object RegistrationValidation {

    private val mobile = Regex("^07[2389]\\d{7}$")
    private val email = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val isoDate = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** Exactly 10 digits, starting 072, 073, 078 or 079. Spaces and dashes are ignored; +250 is not accepted. */
    fun normalizePhone(raw: String): String? = raw.filter { it.isDigit() }.takeIf { mobile.matches(it) }

    fun phoneProblem(raw: String): String? =
        if (normalizePhone(raw) == null) "Enter a 10-digit Rwandan mobile number starting 072, 073, 078 or 079." else null

    fun emailProblem(raw: String): String? =
        if (email.matches(raw.trim())) null else "Enter an email address like name@example.com."

    fun passwordProblem(password: String): String? = when {
        password.length < 12 -> "Use at least 12 characters for your password."
        !password.any { it.isLetter() } || !password.any { it.isDigit() } ->
            "Use letters and at least one number in your password."
        else -> null
    }

    /** Exactly 16 digits, nothing else. */
    fun nationalIdProblem(raw: String): String? =
        if (raw.length == 16 && raw.all { it in '0'..'9' }) null else "A national ID has exactly 16 digits."

    fun dateProblem(raw: String): String? =
        if (isoDate.matches(raw.trim())) null else "Use the date as YYYY-MM-DD, e.g. 1990-05-14."

    fun isAsked(question: QuestionDto, answers: Map<String, JsonElement>): Boolean {
        val condition = question.condition ?: return true
        return when (val answer = answers[condition.key]) {
            is JsonArray -> answer.any { (it as? JsonPrimitive)?.content == condition.includes }
            is JsonPrimitive -> answer.content == condition.includes
            else -> false
        }
    }

    fun answerProblems(questions: List<QuestionDto>, answers: Map<String, JsonElement>): List<String> =
        questions.filter { isAsked(it, answers) }.mapNotNull { question ->
            val answer = answers[question.key]
            val empty = answer == null || (answer is JsonPrimitive && answer.content.isBlank()) ||
                (answer is JsonArray && answer.isEmpty())
            // The wording the design asks for, where it asks for it; otherwise the field's name and what is missing.
            when {
                question.required && empty && question.key == "productions" -> "Select at least one production type."
                question.required && empty && question.key == "hives" -> "Select at least one hive type."
                question.required && empty -> "${QuestionGroups.fullLabel(question)} is required."
                question.type == "number" && !empty && answer is JsonPrimitive &&
                    answer.content.replace(Regex("[\\s,]"), "").toLongOrNull() == null ->
                    "Enter a whole number, for example 120."
                else -> null
            }
        }
}
