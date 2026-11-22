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
    fun normalizesInternationalRwandanMobileNumbers() {
        assertEquals("0787358142", RegistrationValidation.normalizePhone("+250 787 358 142"))
        assertEquals(null, RegistrationValidation.normalizePhone("061 735 8142"))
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
