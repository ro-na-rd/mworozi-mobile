package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlin.test.Test
import kotlin.test.assertEquals

class HoneyTraceDtoTest {
    @Test
    fun decodesTraceStepsFromTheServer() {
        val trace = MworoziJson.decodeFromString<HoneyTraceDto>(
            """{"code":"HNY-42","kind":"honey","title":"Batch 42","steps":[{"date":"2026-03-04","stage":"Harvested","detail":"Apiary A","reference":"HAR-8"}]}""",
        )

        assertEquals("HNY-42", trace.code)
        assertEquals("Harvested", trace.steps.single().stage)
        assertEquals("HAR-8", trace.steps.single().reference)
    }
}
