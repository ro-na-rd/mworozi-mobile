package rw.mworozi.mobile.data

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MemberWorkbookTest {
    @Test
    fun crc32MatchesTheStandardCheckValue() {
        assertEquals(0xCBF43926.toInt(), crc32("123456789".encodeToByteArray()))
        assertEquals(0, crc32(ByteArray(0)))
    }

    @Test
    fun isoDatesBecomeTheTemplatesDayMonthYear() {
        assertEquals("14/03/1990", templateDate("1990-03-14"))
        assertEquals("04/07/2001", templateDate("2001-7-4"))
        assertEquals("14/03/1990", templateDate("14/03/1990"))
        assertEquals("", templateDate(" "))
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun workbookIsAZipWithTheSheetAndEscapedValues() {
        val bytes = memberWorkbook(listOf(sample))
        // A ZIP starts with a local file header and ends with the end-of-central-directory record.
        assertEquals(listOf(0x50, 0x4B, 0x03, 0x04), bytes.take(4).map { it.toInt() and 0xFF })
        val end = bytes.size - 22
        assertEquals(listOf(0x50, 0x4B, 0x05, 0x06), bytes.drop(end).take(4).map { it.toInt() and 0xFF })
        val text = bytes.decodeToString()
        assertTrue("xl/worksheets/sheet1.xml" in text)
        assertTrue("Mukamana &amp; Sons farm" in text, "values are XML-escaped")
        assertTrue("""<c r="N2" t="inlineStr">""" in text, "the email is the 14th column")
        assertTrue("0781234567" in text, "the phone keeps its leading zero")
        // For checking with Apache POI, as the server reads it (see the test report's output).
        println("MEMBER_WORKBOOK_BASE64=" + Base64.encode(bytes))
    }

    private val sample = MemberRow(
        firstName = "Josiane",
        lastName = "Mukamana",
        phone = "0781234567",
        nationalId = "1199080012345012",
        district = "Gicumbi",
        sector = "Byumba",
        cell = "Gacurabwenge",
        actorType = "Farmer",
        village = "Rebero",
        farmName = "Mukamana & Sons farm",
        sex = "Female",
        dateOfBirth = templateDate("1990-03-14"),
        farmType = "Breeding",
        email = "josiane@example.rw",
    )
}
