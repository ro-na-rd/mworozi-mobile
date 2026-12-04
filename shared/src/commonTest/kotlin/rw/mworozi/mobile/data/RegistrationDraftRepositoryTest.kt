package rw.mworozi.mobile.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegistrationDraftRepositoryTest {
    private val json = Json

    @Test
    fun parsesTheWebDraftEnvelope() {
        val data = parseRegistrationDraftBody(
            """{"data":{"values":{"category":"poultry","actor":"farmer"},"flow":{"step":"about"}}}""",
            json,
        )
        val values = data?.get("values") as? JsonObject
        val flow = data?.get("flow") as? JsonObject

        assertEquals(JsonPrimitive("poultry"), values?.get("category"))
        assertEquals(JsonPrimitive("about"), flow?.get("step"))
    }

    @Test
    fun treatsAnEmptyDraftResponseAsMissing() {
        assertNull(parseRegistrationDraftBody("", json))
        assertNull(parseRegistrationDraftBody("\"\"", json))
        assertNull(parseRegistrationDraftBody("{}", json))
    }
}
