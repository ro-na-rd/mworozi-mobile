package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VetRequestApiDtoTest {
    @Test
    fun decodesAnOpenRequestWaitingForTheFarmerToChooseAVet() {
        val r = MworoziJson.decodeFromString<FarmerVetRequestDto>(
            """{"id":"r1","code":"SR-2026-00042","reason":"SICK_BIRDS","urgency":"TODAY","details":"20 hens are weak",
                "status":"NEW","createdAt":"2026-12-01T08:00:00Z","waitingFor":"YOU","proposals":2,"declinedBy":"Dr. Uwase",
                "declineReason":"Did not answer in time."}""",
        )

        assertEquals("SR-2026-00042", r.code)
        assertEquals("NEW", r.status)
        assertEquals("YOU", r.waitingFor)
        assertEquals(2, r.proposals)
        assertEquals("Dr. Uwase", r.declinedBy)
        assertNull(r.vetName)
    }

    @Test
    fun decodesACompletedVisitWithARating() {
        val r = MworoziJson.decodeFromString<FarmerVetRequestDto>(
            """{"id":"r2","code":"SR-2026-00010","reason":"VACCINATION","urgency":"THIS_WEEK","details":"Yearly vaccine",
                "status":"COMPLETED","createdAt":"2026-11-01T08:00:00Z","vetName":"Dr. Kagame","vetPhone":"0788000000",
                "completedAt":"2026-11-05T10:00:00Z","rating":4,"ratingNote":"On time"}""",
        )

        assertEquals("COMPLETED", r.status)
        assertEquals("Dr. Kagame", r.vetName)
        assertEquals(4, r.rating)
        assertEquals("On time", r.ratingNote)
    }

    @Test
    fun aMissingOrNullFieldFallsBackToItsDefault() {
        val r = MworoziJson.decodeFromString<FarmerVetRequestDto>("""{"id":"r3","vetName":null,"proposals":null}""")

        assertEquals("", r.code)
        assertEquals("", r.status)
        assertNull(r.vetName)
        assertEquals(0, r.proposals)
    }

    @Test
    fun aNewRequestEncodesOnlyWhatItNeeds() {
        // The app's Json leaves nulls out of requests (see MworoziJson's doc comment), so a request with no chosen
        // vet or slot does not send those keys at all; the server treats their absence as "ask the association".
        val body = NewVetRequestDto(reason = "SICK_BIRDS", urgency = "TODAY", details = "20 hens are weak", vetId = "v1")
        val json = MworoziJson.encodeToString(body)

        assertTrue(json.contains("\"reason\":\"SICK_BIRDS\""))
        assertTrue(json.contains("\"vetId\":\"v1\""))
        assertTrue(!json.contains("slotStart"))
    }

    @Test
    fun decodesAVetWithOpenBookingSlots() {
        val v = MworoziJson.decodeFromString<FarmVetDto>(
            """{"id":"v1","name":"Dr. Kagame","category":"DOCTOR","distanceMetres":450,"availability":"AVAILABLE",
                "takesBookings":true,"slots":[{"date":"2026-12-10","start":"08:00:00","end":"10:00:00","status":"OPEN"}],
                "proposed":false}""",
        )

        assertEquals("Dr. Kagame", v.name)
        assertEquals(1, v.slots.size)
        assertEquals("08:00:00", v.slots.first().start)
        assertTrue(v.takesBookings)
    }
}
