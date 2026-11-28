package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.WhenDto

class RegistrationRulesTest {

    @Test
    fun phoneIsTenDigitsStartingWithAMobilePrefix() {
        assertEquals("0787358142", RegistrationRules.normalizePhone("0787 358 142"))
        assertEquals("0727358142", RegistrationRules.normalizePhone("0727358142"))
        assertNull(RegistrationRules.normalizePhone("+250 787 358 142")) // 12 digits: not accepted
    }

    @Test
    fun phoneRejectsOtherNumbers() {
        assertNull(RegistrationRules.normalizePhone("0617358142")) // not a mobile prefix
        assertNull(RegistrationRules.normalizePhone("078735814")) // too short
    }

    @Test
    fun nationalIdIsExactlySixteenDigits() {
        assertNull(RegistrationRules.nationalIdProblem("1199080123456012"))
        assertTrue(RegistrationRules.nationalIdProblem("119908012345601") != null)
        assertTrue(RegistrationRules.nationalIdProblem("11990801234560123") != null)
    }

    @Test
    fun passwordNeedsTwelveCharactersLettersAndANumber() {
        assertNull(RegistrationRules.passwordProblem("green-hills-2026"))
        assertTrue(RegistrationRules.passwordProblem("short1") != null)
        assertTrue(RegistrationRules.passwordProblem("onlyletterslong") != null)
    }

    @Test
    fun conditionalQuestionsAreAskedOnlyWhenTheirAnswerMatches() {
        val question = QuestionDto(
            key = "modernHives",
            label = "Modern hives",
            type = "number",
            condition = WhenDto(key = "hives", includes = "modern"),
        )
        assertTrue(!RegistrationRules.isAsked(question, emptyMap()))
        assertTrue(RegistrationRules.isAsked(question, mapOf("hives" to JsonArray(listOf(JsonPrimitive("modern"))))))
        assertTrue(!RegistrationRules.isAsked(question, mapOf("hives" to JsonArray(listOf(JsonPrimitive("traditional"))))))
    }

    @Test
    fun requiredQuestionsMustBeAnswered() {
        val questions = listOf(QuestionDto(key = "now", label = "Hives in use", type = "number", required = true))
        assertEquals(listOf("Hives in use is required."), RegistrationRules.answerProblems(questions, emptyMap()))
        assertEquals(emptyList<String>(), RegistrationRules.answerProblems(questions, mapOf("now" to JsonPrimitive(24))))
    }

    @Test
    fun numberAnswersMustBeNumbers() {
        val questions = listOf(QuestionDto(key = "now", label = "Hives in use", type = "number"))
        assertEquals(
            listOf("Enter a whole number, for example 120."),
            RegistrationRules.answerProblems(questions, mapOf("now" to JsonPrimitive("twenty"))),
        )
    }
}
