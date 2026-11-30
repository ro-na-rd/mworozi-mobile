package rw.mworozi.mobile.domain

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The rules of issues #74, #75 and #79 (mobile registration). */
class RegistrationIssuesTest {
    // 2026-11-30 10:00 UTC (12:00 in Kigali).
    private val now = 1_796_032_800_000L

    @Test
    fun ageFromDateOfBirth() {
        assertEquals(36, RegistrationValidation.ageYears("1990-05-14", now))
        assertEquals(15, RegistrationValidation.ageYears("2010-12-01", now))
        assertEquals(16, RegistrationValidation.ageYears("2010-11-30", now))
        assertNull(RegistrationValidation.ageYears("14/05/1990", now))
    }

    @Test
    fun dateOfBirthRules() {
        assertEquals("Enter your date of birth.", RegistrationValidation.dateOfBirthProblem("", now))
        assertEquals("You must be at least 16 years old.", RegistrationValidation.dateOfBirthProblem("2012-01-01", now))
        assertNull(RegistrationValidation.dateOfBirthProblem("1990-05-14", now))
    }

    @Test
    fun nationalIdAllowsSpaces() {
        assertNull(RegistrationValidation.nationalIdProblem("1 1990 8 0123456 0 12"))
        assertEquals("A national ID has 16 digits.", RegistrationValidation.nationalIdProblem("1199080123"))
    }

    @Test
    fun pigCapacity() {
        val over = mapOf("breederNow" to JsonPrimitive(40), "meatNow" to JsonPrimitive(30), "capacity" to JsonPrimitive(60))
        assertEquals("Cannot be more than the maximum capacity.", RegistrationValidation.pigCapacityProblem(over))
        assertNull(RegistrationValidation.pigCapacityProblem(over + ("capacity" to JsonPrimitive("1,000"))))
    }

    @Test
    fun whatYouNeedHasTheSectorItem() {
        assertEquals("Pigs now, maximum capacity and housing type", RegistrationValidation.whatYouNeed("piggery").last())
        assertEquals("Each apiary's village, or be standing at it to use your location", RegistrationValidation.whatYouNeed("apiculture")[2])
    }
}
