package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlin.test.Test
import kotlin.test.assertEquals

class AssociationAdminDtosTest {
    @Test
    fun decodesMemberImportReviewAndSettings() {
        val check = MworoziJson.decodeFromString<AssociationImportCheckDto>(
            """{"fileName":"members.xlsx","rows":2,"ready":1,"errors":1,"duplicates":0,"issues":[{"row":3,"name":"Aline","check":"ERROR","message":"Enter a phone number.","fields":["phone"]}],"preview":[{"row":2,"name":"Eric","actorType":"Farmer","check":"READY"}]}""",
        )
        val settings = MworoziJson.decodeFromString<AssociationSettingsDto>(
            """{"association":"Pig Farmers Association","lists":[{"name":"pig_breeds","title":"Pig breeds","fixed":false,"colours":false,"options":[{"value":"local","label":"Local","active":true,"added":true,"labels":{"rw":"Kavukire"}}]}],"rules":[{"name":"min_weight","title":"Minimum weight","unit":"kg","value":35.0,"defaultValue":30.0,"min":1.0,"max":100.0,"history":[]}]}""",
        )

        assertEquals(1, check.ready)
        assertEquals("phone", check.issues.single().fields.single())
        assertEquals("Kavukire", settings.lists.single().options.single().labels["rw"])
        assertEquals(35.0, settings.rules.single().value)
    }
}
