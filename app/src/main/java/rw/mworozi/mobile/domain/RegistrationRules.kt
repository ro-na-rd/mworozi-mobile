package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.net.QuestionDto

/**
 * The checks the API makes, repeated on the phone so mistakes are shown before the form is sent.
 * Kept free of Android code so they can be unit-tested on the JVM.
 */
object RegistrationRules {

    private val mobile = Regex("^07[2389]\\d{7}$")
    private val email = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val isoDate = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** Rwandan mobile: 10 digits starting 072, 073, 078 or 079. Spaces and +250 are accepted. Returns 07… or null. */
    fun normalizePhone(raw: String): String? {
        var digits = raw.filter { it.isDigit() }
        if (digits.length == 12 && digits.startsWith("250")) digits = digits.substring(3)
        return digits.takeIf { mobile.matches(it) }
    }

    fun phoneProblem(raw: String): String? =
        if (normalizePhone(raw) == null) "Enter a Rwandan mobile number, e.g. 0787 358 142." else null

    fun emailProblem(raw: String): String? =
        if (email.matches(raw.trim())) null else "Enter an email address like name@example.com."

    fun passwordProblem(password: String): String? = when {
        password.length < 12 -> "The password needs at least 12 characters."
        !password.any { it.isLetter() } || !password.any { it.isDigit() } -> "The password needs letters and a number."
        else -> null
    }

    fun nationalIdProblem(raw: String): String? =
        if (raw.filter { it.isDigit() }.length == 16) null else "A national ID has 16 digits."

    fun dateProblem(raw: String): String? =
        if (isoDate.matches(raw.trim())) null else "Use the date as YYYY-MM-DD, e.g. 1990-05-14."

    /** A question with `when` is asked only when that answer includes the value. */
    fun isAsked(question: QuestionDto, answers: Map<String, JsonElement>): Boolean {
        val condition = question.condition ?: return true
        return when (val answer = answers[condition.key]) {
            is JsonArray -> answer.any { (it as? JsonPrimitive)?.content == condition.includes }
            is JsonPrimitive -> answer.content == condition.includes
            else -> false
        }
    }

    /** Problems with the answers for one site. Required questions that are asked must be answered. */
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
