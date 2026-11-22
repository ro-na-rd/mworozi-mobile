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

    fun normalizePhone(raw: String): String? {
        var digits = raw.filter { it.isDigit() }
        if (digits.length == 12 && digits.startsWith("250")) digits = "0" + digits.substring(3)
        return digits.takeIf { mobile.matches(it) }
    }

    fun phoneProblem(raw: String): String? =
        if (normalizePhone(raw) == null) "Enter a Rwandan mobile number, e.g. 0787 358 142." else null

    fun emailProblem(raw: String): String? =
        if (email.matches(raw.trim())) null else "Enter an email address like name@example.com."

    fun passwordProblem(password: String): String? = when {
        password.length < 12 -> "The password needs at least 12 characters."
        !password.any { it.isLetter() } || !password.any { it.isDigit() } ->
            "The password needs letters and a number."
        else -> null
    }

    fun nationalIdProblem(raw: String): String? =
        if (raw.filter { it.isDigit() }.length == 16) null else "A national ID has 16 digits."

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
            when {
                question.required && empty -> "${question.label} is required."
                question.type == "number" && !empty && answer is JsonPrimitive &&
                    answer.content.toDoubleOrNull() == null -> "${question.label} must be a number."
                else -> null
            }
        }
}
