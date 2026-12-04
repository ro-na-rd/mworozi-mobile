package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlin.test.Test
import kotlin.test.assertEquals

class AssociationServiceDispatchDtoTest {
    @Test
    fun decodesRequestIdAndProviderDispatchDetails() {
        val services = MworoziJson.decodeFromString<AssociationServicesDto>(
            """{"indicators":[{"label":"Covered farms","pct":64,"detail":"7 of 11 farms"}],"requests":[{"id":"req-42","code":"SR-42","submitted":"2026-03-04","member":"Aline","details":"Vaccination","state":"NEW","status":"Open","sentTo":[]}]}""",
        )
        val dispatch = MworoziJson.decodeFromString<AssociationServiceDispatchDto>(
            """{"request":{"id":"req-42","code":"SR-42"},"vets":[{"siteId":"site-8","name":"Dr Aline","servesSector":true,"availability":"AVAILABLE","openVisits":2}]}""",
        )

        assertEquals(64, services.indicators.single().pct)
        assertEquals("req-42", services.requests.single().id)
        assertEquals("Aline", services.requests.single().member)
        assertEquals("site-8", dispatch.vets.single().siteId)
        assertEquals(2, dispatch.vets.single().openVisits)
    }
}
