package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals

class AssociationOperationsDtoTest {
    @Test
    fun readsVetRequestsAndCandidateAssignments() {
        val result = MworoziJson.decodeFromString<AssociationVetRequestsDto>(
            """{"needsVets":1,"open":2,"requests":[{"id":"req-1","code":"SR-2026-00042","farm":{"name":"Hill Farm","farmer":"Aline","district":"Gicumbi"},"reason":"Sick birds","urgency":"TODAY","state":"NEEDS_VETS"}]}""",
        )

        assertEquals(1, result.needsVets)
        assertEquals("Hill Farm", result.requests.single().farm?.name)
        assertEquals(
            """{"vetIds":["vet-1"],"note":"Available today"}""",
            MworoziJson.encodeToString(AssignAssociationVetDto(listOf("vet-1"), "Available today")),
        )
    }

    @Test
    fun serializesTrainingWithOptionalCapacityOmitted() {
        assertEquals(
            """{"title":"Animal health","valueChain":"piggery","topic":"Biosecurity","heldOn":"2026-12-20","place":"Gicumbi"}""",
            MworoziJson.encodeToString(
                NewAssociationTrainingDto(
                    title = "Animal health",
                    valueChain = "piggery",
                    topic = "Biosecurity",
                    heldOn = "2026-12-20",
                    place = "Gicumbi",
                ),
            ),
        )
    }

    @Test
    fun serializesExistingVetLookupIdentifier() {
        assertEquals(
            """{"identifier":"+250788123456"}""",
            MworoziJson.encodeToString(AddExistingAssociationVetDto("+250788123456")),
        )
    }

    @Test
    fun readsCommunicationRecipientsAndNotifications() {
        val communication = MworoziJson.decodeFromString<AssociationCommunicationDto>(
            """{"audiences":[{"value":"ROLE:farmer","label":"Farmers","members":24}],"messages":[{"title":"Meeting","body":"Friday"}],"sentToday":1,"perDay":10}""",
        )
        val notifications = MworoziJson.decodeFromString<MyNotificationsDto>(
            """{"unread":1,"archived":0,"items":[{"id":"notice-1","category":"SYSTEM","title":"Update","body":"New information","read":false,"createdAt":"2026-12-01T10:00:00Z"}]}""",
        )

        assertEquals("ROLE:farmer", communication.audiences.single().value)
        assertEquals("Meeting", communication.messages.single()["title"]?.toString()?.trim('"'))
        assertEquals("Update", notifications.items.single().title)
    }

    @Test
    fun readsReportRunsAndGeneratesForASelectedPeriod() {
        val run = MworoziJson.decodeFromString<AdminReportRunDto>(
            """{"id":"run-1","kind":"MANUAL","runDay":"2026-12-04","summary":[{"type":"farm-monthly-poultry","period":"2026-11","created":3,"revised":1,"unchanged":2,"locked":0}]}""",
        )

        assertEquals(3, run.summary.single().created)
        assertEquals(
            """{"type":"farm-monthly-poultry","period":"2026-11","tell":true}""",
            MworoziJson.encodeToString(GenerateAdminReportDto("farm-monthly-poultry", "2026-11")),
        )
    }
}
