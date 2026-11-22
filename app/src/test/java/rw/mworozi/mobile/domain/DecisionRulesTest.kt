package rw.mworozi.mobile.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionRulesTest {

    @Test
    fun aRejectionNeedsAReason() {
        assertEquals("Say why, so the farmer knows (at least 3 characters).", DecisionRules.noteProblem(""))
        assertEquals("Say why, so the farmer knows (at least 3 characters).", DecisionRules.noteProblem("  ok "))
        assertNull(DecisionRules.noteProblem("The member ID does not match."))
    }

    @Test
    fun aLongNoteIsRefused() {
        assertTrue(DecisionRules.noteProblem("x".repeat(501))!!.contains("500"))
        assertNull(DecisionRules.noteProblem("x".repeat(500)))
    }

    @Test
    fun searchFindsByNameReferenceAndPhone() {
        val name = "Aline Mukamana"
        val ref = "REG-000123"
        val phone = "0788 123 456"
        assertTrue(DecisionRules.matches("", ref, name, phone))
        assertTrue(DecisionRules.matches("aline", ref, name, phone))
        assertTrue(DecisionRules.matches("REG-000123", ref, name, phone))
        assertTrue(DecisionRules.matches("123", ref, name, phone))
        assertTrue(DecisionRules.matches("0788123", ref, name, phone))
        assertFalse(DecisionRules.matches("Habimana", ref, name, phone))
        assertFalse(DecisionRules.matches("124", ref, name, phone))
    }
}
