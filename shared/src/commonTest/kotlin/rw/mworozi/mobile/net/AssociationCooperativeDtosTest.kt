package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals

class AssociationCooperativeDtosTest {
    @Test
    fun encodesAssociationCreateAndPartialUpdateBodies() {
        val create = MworoziJson.encodeToString(
            AddAdminAssociationDto(
                name = "Gicumbi Farmers Cooperative",
                category = "piggery",
                shortName = "GFC",
                code = "gicumbi-farmers",
            ),
        )
        val update = MworoziJson.encodeToString(
            UpdateAdminAssociationDto(
                name = "Gicumbi Cooperative",
                shortName = "",
                active = false,
            ),
        )

        assertEquals(
            """{"name":"Gicumbi Farmers Cooperative","category":"piggery","shortName":"GFC","code":"gicumbi-farmers"}""",
            create,
        )
        assertEquals("""{"name":"Gicumbi Cooperative","shortName":"","active":false}""", update)
    }

    @Test
    fun decodesAssociationDirectoryRows() {
        val row = MworoziJson.decodeFromString<AdminAssociationRowDto>(
            """{"code":"gicumbi-farmers","name":"Gicumbi Farmers Cooperative","shortName":"GFC","category":"piggery","members":4,"admins":1,"sortOrder":2,"active":false}""",
        )

        assertEquals("gicumbi-farmers", row.code)
        assertEquals(4, row.members)
        assertEquals(1, row.admins)
        assertEquals(false, row.active)
    }
}
