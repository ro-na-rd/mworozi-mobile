package rw.mworozi.mobile.net

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import rw.mworozi.mobile.ui.isIsoDay
import rw.mworozi.mobile.ui.shiftIsoDay

class AssociationExtrasDtosTest {
    @Test
    fun readsAssociationVetsWithNullsAndUnknownFields() {
        val list = MworoziJson.decodeFromString(
            ListSerializer(AssociationVetRequestDto.serializer()),
            """[{"vet":{"id":"v1","firstName":"Aline","lastName":"Uwase","phone":"0788123456","email":"aline@example.rw",
               "nationalId":null,"category":"DOCTOR","categoryName":"Veterinary doctor","licenceNumber":"RCVD-0412",
               "licenceValidUntil":"2026-12-31","licenceStatus":"ACTIVE","licenceExpired":false,"worksFor":"PRIVATE_PRACTICE",
               "employer":null,"specialisation":null,"yearsOfExperience":null,
               "areas":[{"id":12,"name":"Byumba","level":"SECTOR","within":"Gicumbi","district":"Gicumbi"}],
               "valueChains":[{"code":"poultry","name":"Poultry"}],"source":"ASSOCIATION","addedBy":"rpia",
               "associations":[{"code":"rpia","name":"RPIA","status":"APPROVED","paused":true,"pausedUntil":"2026-12-15","pauseReason":"Licence"}],
               "status":"INVITED","photo":null,"externalId":null,"createdBy":"x","createdAt":"2026-11-01T08:00:00Z"},
              "request":{"code":"rpia","name":"RPIA","status":"APPROVED","note":null,"requestedAt":"2026-11-01T08:00:00Z",
               "paused":true,"pausedUntil":"2026-12-15","pauseReason":"Licence"}}]""",
        )
        val r = list.single()
        assertEquals("Aline", r.vet.firstName)
        assertEquals("Byumba", r.vet.areas.single().name)
        assertEquals(true, r.request.paused)
        assertEquals("2026-12-15", r.request.pausedUntil)
        assertNull(r.vet.yearsOfExperience)
    }

    @Test
    fun readsVetWorkAndReports() {
        val work = MworoziJson.decodeFromString(
            VetWorkDto.serializer(),
            """{"now":{"status":"BUSY","statusFrom":"VISIT","statusNote":null,"statusUntil":"2026-11-26T16:00","inWorkingHours":true,
               "openRequests":2,"bookings":1,"hours":[{"weekday":1,"from":"08:00","to":"17:00"}]},
              "figures":{"days":90,"visits":4,"farms":3,"asked":6,"accepted":4,"declined":1,"unanswered":1,"acceptMinutes":null,"rating":4.5,"ratings":2},
              "open":[{"id":"q1","code":"SR-2026-00042","farmId":"f1","farm":"Hill Farm","farmer":"Jean","farmerPhone":"0788",
               "reason":"Sick birds","state":"PLANNED","plannedOn":"2026-12-06","plannedAt":"09:30:00","slotStart":null,"urgency":"TODAY","since":"2026-12-04T10:00:00Z"}],
              "reports":[{"id":"q2","code":"SR-2026-00041","farm":"Hill Farm","ourVet":true,
               "report":{"findings":"Weak birds","diagnosis":null,"animals":12,"completedAt":"2026-12-01T10:00:00Z"}}],
              "ratings":[{"code":"SR-2026-00040","farm":"Hill Farm","farmer":"Jean","stars":5,"note":null,"on":"2026-11-30"}],
              "coverage":{"near":10,"inside":4,"total":40}}""",
        )
        assertEquals("BUSY", work.now?.status)
        assertNull(work.figures.acceptMinutes)
        assertEquals("PLANNED", work.open.single().state)
        assertEquals(12, work.reports.single().report.animals)
        assertEquals(40, work.coverage.total)

        val reports = MworoziJson.decodeFromString(
            VetReportsDto.serializer(),
            """{"reports":[],"total":0,"from":"2026-09-07","to":"2026-12-05"}""",
        )
        assertEquals("2026-12-05", reports.to)
    }

    @Test
    fun serializesNewVetWithoutEmptyOptionalFields() {
        val json = MworoziJson.encodeToString(
            NewAssociationVetDto(
                firstName = "Aline",
                lastName = "Uwase",
                phone = "0788123456",
                email = "aline@example.rw",
                category = "CAHW",
                worksFor = "ASSOCIATION",
                areaIds = listOf(12, 13),
            ),
        )
        assertEquals(
            """{"firstName":"Aline","lastName":"Uwase","phone":"0788123456","email":"aline@example.rw","category":"CAHW","worksFor":"ASSOCIATION","areaIds":[12,13]}""",
            json,
        )
    }

    @Test
    fun readsMemberFarmVetsAndCandidates() {
        val farms = MworoziJson.decodeFromString(
            ListSerializer(FarmVetsDto.serializer()),
            """[{"farm":{"id":"f1","code":"PF-GCM-00042","name":"Hill Farm","farmer":"Jean","farmerPhone":"0788","sector":"Byumba","district":"Gicumbi"},
               "vets":[{"id":"a1","vetId":"v1","name":"Aline","phone":null,"categoryName":"Veterinary doctor","offered":false,
               "covers":null,"distanceKm":null,"assignedAt":"2026-11-01T08:00:00Z","assignedBy":null}]}]""",
        )
        assertEquals("a1", farms.single().vets.single().id)
        assertFalse(farms.single().vets.single().offered)
        val candidates = MworoziJson.decodeFromString(
            ListSerializer(VetAvailabilityDto.serializer()),
            """[{"id":"v2","name":"Eric","status":"AVAILABLE","hours":[],"areas":[],"openRequests":0,"bookings":0,"workload":0,"clients":3,"covers":"INSIDE","distanceKm":0.0}]""",
        )
        assertEquals("INSIDE", candidates.single().covers)
        assertEquals(
            """{"farmId":"f1","vetId":"v2"}""",
            MworoziJson.encodeToString(AssignFarmVetDto("f1", "v2")),
        )
    }

    @Test
    fun readsMemberDetailSitesAndRecordsAccount() {
        val detail = MworoziJson.decodeFromString(
            AssociationMemberDetailDto.serializer(),
            """{"reference":"REG-000132","firstName":"Jean","lastName":"Habimana","status":"APPROVED","anchorReview":null,
               "siteDetails":[{"id":"s1","name":"Second farm","latitude":-1.5,"longitude":30.1,"villageId":7,"status":"PENDING",
               "anchorReview":{"decision":"FORWARDED","by":"Aline","note":"Fine","at":"2026-11-20T10:00:00Z"},
               "history":[{"on":"2026-11-19","by":"Jean","event":"Added","detail":"x"}],"anchors":[{"name":"Aline","phone":"0788"}]}],
               "removedSites":[]}""",
        )
        assertEquals("FORWARDED", detail.siteDetails.single().anchorReview?.decision)
        assertEquals("Aline", detail.siteDetails.single().anchors.single().name)

        val records = MworoziJson.decodeFromString(
            AssociationMemberRecordsDto.serializer(),
            """{"account":{"userId":"u1","status":"PENDING","operational":"ACTIVE","anchor":false,"createdAt":"2026-11-01T08:00:00Z",
               "lastSignInAt":null,"emailVerified":false,"twoStep":false,"team":[],"history":[]},"farms":[],"activity":[]}""",
        )
        assertEquals("u1", records.account?.userId)
        assertEquals("PENDING", records.account?.status)

        val link = MworoziJson.decodeFromString(
            MemberActivationDto.serializer(),
            """{"name":"Jean","phone":"0788","email":null,"link":"https://mworozi.rw/activate/abc","expiresAt":"2026-12-12T00:00:00Z"}""",
        )
        assertNull(link.email)
    }

    @Test
    fun readsAnchorWorkAndFlags() {
        val work = MworoziJson.decodeFromString(
            AnchorWorkDto.serializer(),
            """{"scope":{"level":"SECTOR","areas":[{"id":5,"name":"Byumba","level":"SECTOR","within":"Gicumbi district"}]},
               "stats":{"farmers":20,"waiting":2,"forwarded":1,"rejected":0,"visits":3,"followUpsDue":1,"openFlags":1,"messages":2,"farmsWaiting":0},
               "reviews":[{"reference":"REG-1","firstName":"A","lastName":"B","status":"SUBMITTED","anchorReview":{"decision":"FORWARDED"}}],
               "visits":[{"id":"v1","reference":"REG-1","farmer":"A B","visitedOn":"2026-11-10","purpose":"Routine","followUpDone":false}],
               "flags":[{"id":"fl1","reference":"REG-1","farmer":"A B","reason":"Farm not active","status":"OPEN","by":"Aline"}],
               "messages":[{"id":"m1","title":"Vaccination","body":"Next week","recipients":20,"audience":"All farmers in your area"}]}""",
        )
        assertEquals("Byumba", work.scope.areas.single().name)
        assertEquals(20, work.stats.farmers)
        assertEquals("OPEN", work.flags.single().status)
        assertEquals("""{"note":"Visited, all fine."}""", MworoziJson.encodeToString(ResolveFlagDto("Visited, all fine.")))
    }

    @Test
    fun readsAnalyticsAndOperationsPage() {
        val analytics = MworoziJson.decodeFromString(
            AssociationAnalyticsDto.serializer(),
            """{"months":12,"district":null,"actor":null,"districts":["Gicumbi"],"actors":[{"role":"farmer","title":"Farmer"}],
               "kpis":[{"label":"Members","value":"120","sub":"+4"}],
               "charts":[{"key":"districts","title":"Members by district","meta":"Now","unit":"members","bars":[{"label":"Gicumbi","value":120.0}],"note":null}]}""",
        )
        assertEquals("Gicumbi", analytics.charts.single().bars.single().label)

        val page = MworoziJson.decodeFromString(
            AssociationOperationsDto.serializer(),
            """{"kind":"broilers","title":"Broilers","sub":"Farms","columns":[{"key":"name","title":"Farm","num":false,"mono":false,"sub":"owner"}],
               "filters":[{"key":"district","label":"District"}],
               "rows":[{"userId":"u1","reference":"REG-1","siteId":null,"suspended":false,"pendingActivation":true,"photo":null,
               "values":{"name":"Hill Farm","owner":"Jean","district":null,"birds":4820}}],"foot":null}""",
        )
        assertEquals("district", page.filters.single().key)
        assertTrue(page.rows.single().pendingActivation)
        assertEquals("owner", page.columns.single().sub)
    }

    @Test
    fun shiftsIsoDays() {
        assertEquals("2026-11-06", shiftIsoDay("2026-12-05", -29))
        assertEquals("2025-12-06", shiftIsoDay("2026-12-05", -364))
        assertEquals("2024-03-01", shiftIsoDay("2024-02-28", 2))
        assertEquals("2026-12-05", shiftIsoDay("2026-12-05T10:00:00Z", 0))
        assertNull(shiftIsoDay("soon", 1))
        assertTrue(isIsoDay("2026-02-28"))
        assertFalse(isIsoDay("2026-02-30"))
    }
}
