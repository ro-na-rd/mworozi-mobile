package rw.mworozi.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PasswordRulesTest {

    @Test
    fun acceptsAStrongNewPassword() {
        assertNull(PasswordRules.problem("Correct-horse-2026", "Old-password-1", "Correct-horse-2026"))
    }

    @Test
    fun refusesShortOrPlainPasswords() {
        assertEquals("Use at least 12 characters.", PasswordRules.problem("Short1", "x", "Short1"))
        assertEquals("Use letters and a number.", PasswordRules.problem("onlyletterssss", "x", "onlyletterssss"))
        assertEquals("Use letters and a number.", PasswordRules.problem("1234567890123", "x", "1234567890123"))
    }

    @Test
    fun refusesSameAsCurrentOrMismatch() {
        assertEquals("Choose a password that is different from the current one.", PasswordRules.problem("Same-password-1", "Same-password-1", "Same-password-1"))
        assertEquals("The two passwords do not match.", PasswordRules.problem("Correct-horse-2026", "Old-password-1", "Correct-horse-2027"))
    }
}
