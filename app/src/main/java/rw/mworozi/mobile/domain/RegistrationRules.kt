package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonElement
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.QuestionDto

/**
 * The checks the API makes, repeated on the phone so mistakes are shown before the form is sent.
 * The implementation lives in the shared Kotlin module; this wrapper applies Android's active language.
 */
object RegistrationRules {

    fun normalizePhone(raw: String): String? = RegistrationValidation.normalizePhone(raw)

    fun phoneProblem(raw: String): String? =
        RegistrationValidation.phoneProblem(raw)?.let(::t)

    fun emailProblem(raw: String): String? =
        RegistrationValidation.emailProblem(raw)?.let(::t)

    fun passwordProblem(password: String): String? =
        RegistrationValidation.passwordProblem(password)?.let(::t)

    fun nationalIdProblem(raw: String): String? =
        RegistrationValidation.nationalIdProblem(raw)?.let(::t)

    fun dateProblem(raw: String): String? =
        RegistrationValidation.dateProblem(raw)?.let(::t)

    fun isAsked(question: QuestionDto, answers: Map<String, JsonElement>): Boolean {
        return RegistrationValidation.isAsked(question, answers)
    }

    fun answerProblems(questions: List<QuestionDto>, answers: Map<String, JsonElement>): List<String> =
        RegistrationValidation.answerProblems(questions, answers).map(::t)
}
