package rw.mworozi.mobile.net

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionCookieTest {
    @Test
    fun oneHeader() {
        val change = sessionCookieChange(listOf("mworozi_session=abc123; Path=/; Max-Age=43200; Secure; HttpOnly; SameSite=Lax"))
        assertEquals("abc123", change?.value)
    }

    @Test
    fun headersJoinedWithCommasAsOnIos() {
        val joined = "other=1; Path=/; Expires=Tue, 01 Dec 2026 10:00:00 GMT, mworozi_session=; Path=/; Max-Age=0, mworozi_session=xyz; Path=/; HttpOnly"
        assertEquals("xyz", sessionCookieChange(listOf(joined))?.value)
    }

    @Test
    fun removal() {
        assertEquals(SessionCookieChange(null), sessionCookieChange(listOf("mworozi_session=; Path=/; Max-Age=0")))
    }

    @Test
    fun otherCookiesOnly() {
        assertNull(sessionCookieChange(listOf("theme=dark; Path=/")))
    }
}
