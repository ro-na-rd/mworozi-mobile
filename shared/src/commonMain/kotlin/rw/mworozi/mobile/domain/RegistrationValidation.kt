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

    /** 16 digits; spaces are allowed (issue #75). */
    fun nationalIdProblem(raw: String): String? {
        val digits = raw.filter { it != ' ' }
        return if (digits.length == 16 && digits.all { it in '0'..'9' }) null else "A national ID has 16 digits."
    }

    /**
     * Whole years from a date of birth (YYYY-MM-DD) to today in Kigali, from [nowMillis] (the phone's clock).
     * Null when the date is not a real date.
     */
    fun ageYears(dateOfBirth: String, nowMillis: Long): Int? {
        val parts = dateOfBirth.trim().split('-').mapNotNull { it.toIntOrNull() }
        if (!isoDate.matches(dateOfBirth.trim()) || parts.size != 3) return null
        val (y, m, d) = parts
        if (m !in 1..12 || d !in 1..31) return null
        // Kigali is UTC+2, all year round.
        val (ty, tm, td) = civilFromDays((nowMillis + 2 * 3_600_000L).floorDiv(86_400_000L))
        var age = ty - y
        if (tm < m || (tm == m && td < d)) age--
        return age
    }

    /** The date of birth's problem, if any: required, a real date, at least 16 years ago (issue #75). */
    fun dateOfBirthProblem(raw: String, nowMillis: Long): String? {
        if (raw.isBlank()) return "Enter your date of birth."
        val age = ageYears(raw, nowMillis) ?: return "Use the date as YYYY-MM-DD, e.g. 1990-05-14."
        return when {
            age < 16 -> "You must be at least 16 years old."
            age > 120 -> "Enter your age in years, for example 34."
            else -> null
        }
    }

    /** Pig farms: breeding and fattening pigs together cannot be more than the maximum capacity (issue #79). */
    fun pigCapacityProblem(answers: Map<String, JsonElement>): String? {
        fun number(key: String) = (answers[key] as? JsonPrimitive)?.content?.replace(Regex("[\\s,]"), "")?.toLongOrNull()
        val capacity = number("capacity") ?: return null
        val now = (number("breederNow") ?: 0L) + (number("meatNow") ?: 0L)
        return if (now > capacity) "Cannot be more than the maximum capacity." else null
    }

    /** What a farmer should have ready, shown once a role is chosen (issue #74). */
    fun whatYouNeed(category: String?): List<String> = listOfNotNull(
        "Your phone number",
        "Your association member ID or business TIN, and the phone number linked to it",
        if (category == "apiculture") "Each apiary's village, or be standing at it to use your location"
        else "Each farm's village, or be standing at it to use your location",
        when (category) {
            "poultry" -> "Poultry houses, chickens now and maximum capacity"
            "piggery" -> "Pigs now, maximum capacity and housing type"
            "apiculture" -> "Beehives in use, maximum beehives and hive types"
            else -> null
        },
    )

    /** Days since 1970-01-01 → (year, month, day), proleptic Gregorian (H. Hinnant's algorithm). */
    private fun civilFromDays(days: Long): Triple<Int, Int, Int> {
        val z = days + 719_468
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
        return Triple(y, m, d)
    }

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
