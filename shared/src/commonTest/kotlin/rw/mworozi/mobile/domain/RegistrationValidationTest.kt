package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.net.QuestionDto
import rw.mworozi.mobile.net.WhenDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RegistrationValidationTest {

    @Test
    fun phoneIsExactlyTenDigitsStartingWithAMobilePrefix() {
        assertEquals("0787358142", RegistrationValidation.normalizePhone("0787 358 142"))
        assertEquals(null, RegistrationValidation.normalizePhone("+250 787 358 142")) // 12 digits: not accepted
        assertEquals(null, RegistrationValidation.normalizePhone("061 735 8142"))
        assertEquals(null, RegistrationValidation.normalizePhone("078735814")) // 9 digits
    }

    @Test
    fun nationalIdIsExactlySixteenDigits() {
        assertEquals(null, RegistrationValidation.nationalIdProblem("1199080123456012"))
        assertEquals(true, RegistrationValidation.nationalIdProblem("119908012345601") != null)
        assertEquals(true, RegistrationValidation.nationalIdProblem("11990801234560123") != null)
        assertEquals(true, RegistrationValidation.nationalIdProblem("11990801234560AB") != null)
    }

    @Test
    fun validatesRequiredQuestionsWithConditions() {
        val question = QuestionDto(
            key = "modernHives",
            label = "Modern hives",
            required = true,
            condition = WhenDto(key = "hives", includes = "modern"),
        )

        assertFalse(RegistrationValidation.isAsked(question, emptyMap()))
        assertTrue(
            RegistrationValidation.isAsked(
                question,
                mapOf("hives" to JsonArray(listOf(JsonPrimitive("modern")))),
            ),
        )
        assertEquals(
            listOf("Modern hives is required."),
            RegistrationValidation.answerProblems(listOf(question), mapOf("hives" to JsonPrimitive("modern"))),
        )
    }
}
