package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import rw.mworozi.mobile.ui.NATIONAL_HEALTH
import rw.mworozi.mobile.ui.NATIONAL_MAP
import rw.mworozi.mobile.ui.NATIONAL_MEMBER
import rw.mworozi.mobile.ui.NATIONAL_MOVEMENTS
import rw.mworozi.mobile.ui.NATIONAL_REGISTRATIONS
import rw.mworozi.mobile.ui.NATIONAL_SECTOR
import rw.mworozi.mobile.ui.nationalCount
import rw.mworozi.mobile.ui.nationalDate
import rw.mworozi.mobile.ui.nationalNumber
import rw.mworozi.mobile.ui.nationalPageForLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NationalDtosTest {
    @Test
    fun readsTheDashboardWithNullsAndMissingFields() {
        val d = MworoziJson.decodeFromString<NationalDashboardDto>(
            """{"period":"Jun – Nov 2026","months":6,"progress":"Month in progress",
              "sectors":[{"category":"poultry","label":"Poultry","actors":12,"members":10,"independent":2,"associations":["RPFA"],
                "pendingAssociation":1,"pendingNational":3,"reporting":null,"healthReported":4,"healthConfirmed":1,
                "outputLabel":"Eggs","output":1234.5,"outputUnit":"trays"}],
              "alerts":[{"on":"2026-11-20","title":"New registration · Aline","sub":"Poultry · Layer farmer","type":"Registration","link":"/dashboard/registrations"}],
              "toApprove":[{"reference":"REG-1","name":"Aline","phone":"0788","category":"poultry","sector":"Poultry","role":"Layer farmer",
                "farm":"Hill","province":null,"district":null,"association":"Not under an association","declared":null,
                "submitted":"2026-11-20","decided":null,"status":"Pending review","note":null,
                "history":[{"on":"2026-11-20","by":"Aline","event":"Submitted","detail":""}],"photo":null}],
              "charts":[{"key":"eggs","title":"Eggs","meta":"trays","unit":"trays","labels":["Oct","Nov"],
                "series":[{"name":"Poultry","values":[10.0,null]}],"note":null,"by":"Month","featured":true}],
              "reporting":{"key":"reporting-now","title":"Farmers reporting","labels":["Poultry"],"series":[{"name":"Farmers reporting","values":[null]}],"by":"Sector"}}""",
        )

        assertEquals(3, d.sectors.single().pendingNational)
        assertNull(d.sectors.single().reporting)
        assertEquals("Registration", d.alerts.single().type)
        assertEquals("Submitted", d.toApprove.single().history.single().event)
        assertEquals(listOf(10.0, null), d.charts.single().series.single().values)
        assertEquals("Sector", d.reporting?.by)
        assertEquals("", d.reporting?.unit)
    }

    @Test
    fun readsContextSectorAndAssociations() {
        val c = MworoziJson.decodeFromString<NationalContextDto>(
            """{"organisation":{"code":"rab","name":"Rwanda Agriculture Board","shortName":"RAB","description":null},"access":"VIEWER",
              "sectors":[{"category":"apiculture","name":"Beekeeping","description":"Bees","associations":[]}],"registrations":2}""",
        )
        assertEquals("RAB", c.organisation?.shortName)
        assertEquals("Beekeeping", c.sectors.single().name)

        val s = MworoziJson.decodeFromString<NationalSectorDto>(
            """{"category":"piggery","label":"Piggery","period":"6 months","months":6,"associations":["RPFA"],
              "kpis":[{"label":"Pigs","value":"1,200","sub":"as last recorded","tone":null}],
              "actors":[{"label":"Breeder","members":4,"independent":null},{"label":"Fattener","members":3,"independent":1}],
              "extra":[],"herd":[{"label":"Sows","value":"40","sub":"","tone":"blue"}],"charts":[]}""",
        )
        assertNull(s.actors.first().independent)
        assertEquals(1, s.actors.last().independent)
        assertEquals("blue", s.herd.single().tone)

        val a = MworoziJson.decodeFromString<List<NationalAssociationDto>>(
            """[{"code":"rpfa","name":"Pig farmers","shortName":null,"category":"piggery","sector":"Piggery","contact":null,"phone":null,
              "members":20,"pending":2,"reporting":55.5,"active":true,"membersBefore":15,"farmsPending":1,"oldestPendingDays":null,
              "decisionDays":2.5,"admins":0,"lastAdminSignIn":null,"trainings":3,"dispatched":4,"openAlerts":1}]""",
        )
        assertEquals(2.5, a.single().decisionDays)
        assertEquals(0, a.single().admins)
    }

    @Test
    fun readsRegistrationsAndFarmersAndWritesTheDecisionBodies() {
        val r = MworoziJson.decodeFromString<NationalRegistrationsDto>(
            """{"kpis":[],"rows":[{"reference":"REG-2","name":"Jean","status":"More information requested","declared":"Bee union","submitted":"2026-11-01"}],
              "associations":[{"code":"rbu","name":"Bee union","category":"apiculture"}]}""",
        )
        assertEquals("Bee union", r.rows.single().declared)
        assertEquals("rbu", r.associations.single().code)

        val f = MworoziJson.decodeFromString<NationalFarmersDto>(
            """{"kpis":[{"label":"Independent farmers","value":"5","sub":"","tone":"green"}],
              "rows":[{"reference":"REG-3","record":"PF-001","name":"Eric","status":"Suspended","approved":"2026-01-02","lastRecord":null,"history":[]}]}""",
        )
        assertEquals("Suspended", f.rows.single().status)
        assertNull(f.rows.single().lastRecord)

        assertEquals("""{"reason":"Not a farmer"}""", MworoziJson.encodeToString(NationalReasonDto("Not a farmer")))
        assertEquals("""{"message":"Send a photo"}""", MworoziJson.encodeToString(NationalMessageDto("Send a photo")))
        assertEquals("""{"association":"rbu"}""", MworoziJson.encodeToString(NationalForwardDto("rbu", null)))
        assertEquals("{}", MworoziJson.encodeToString(NationalNoteDto(null)))
    }

    @Test
    fun readsOversightPages() {
        val map = MworoziJson.decodeFromString<NationalMapDto>(
            """{"points":[{"siteId":"s1","code":"PF-1","name":"Hill","owner":"Eric","role":"BREEDER","roleTitle":"Breeder","category":"piggery",
              "sector":"Piggery","production":null,"district":"Gicumbi","province":"North","area":"Byumba","latitude":-1.58,"longitude":30.06,
              "status":"Active","lastRecord":"2026-11-02"}],
              "districts":[{"district":"Gicumbi","province":"North","farms":1,"independent":0,"businesses":0,"vets":1,"recording":1,"openAlerts":0,
              "geometry":{"type":"Polygon","coordinates":[[[30.0,-1.5],[30.1,-1.5],[30.1,-1.6],[30.0,-1.5]]]}}],
              "roles":[{"role":"BREEDER","title":"Breeder","category":"piggery"}]}""",
        )
        assertEquals(-1.58, map.points.single().latitude)
        assertEquals("Polygon", (map.districts.single().geometry as kotlinx.serialization.json.JsonObject)["type"]?.let { (it as JsonPrimitive).content })

        val m = MworoziJson.decodeFromString<NationalMovementsDto>(
            """{"category":"poultry","sector":"Poultry","period":"6 months","kpis":[],"charts":[],
              "tables":[{"key":"supplies","title":"Chick supplies","sub":"","head":["Date","Quantity","Status"],"rows":[["2026-11-01",500,null]]}]}""",
        )
        val row = m.tables.single().rows.single()
        assertEquals(JsonPrimitive(500), row[1])
        assertEquals(JsonNull, row[2])

        val h = MworoziJson.decodeFromString<NationalHealthDto>(
            """{"period":"6 months","kpis":[],"charts":[],"districts":[],
              "open":[{"reference":"HA-1","on":"2026-11-01","kind":"Suspected disease","status":"Reported","open":true,"affected":null,"deaths":2,"daysOpen":9}],
              "recent":[]}""",
        )
        assertEquals(9, h.open.single().daysOpen)
        assertNull(h.open.single().affected)

        val s = MworoziJson.decodeFromString<NationalServicesDto>(
            """{"period":"6 months","gaps":[{"category":"poultry","sector":"Poultry","district":null,"area":"Rukomo","farms":3}],
              "vets":[{"siteId":"v1","name":"Clinic","availability":"Away","until":"2026-12-10","openVisits":1,"completed":4}],
              "requests":[{"code":"SR-1","on":"2026-11-01","status":"New","provider":null,"hoursToAccept":null,"uncovered":true}],
              "trainings":[{"code":"TR-1","on":"2026-11-03","title":"Biosecurity","attended":null,"registered":12}]}""",
        )
        assertEquals(true, s.requests.single().uncovered)
        assertEquals("Away", s.vets.single().availability)

        val actors = MworoziJson.decodeFromString<NationalBusinessesDto>(
            """{"period":"6 months","kpis":[],"roles":[],"rows":[{"siteId":"b1","code":"HT-1","name":"Hatchery","roleTitle":"Hatchery","volume":"5,000 chicks","issues":2}]}""",
        )
        assertEquals(2, actors.rows.single().issues)

        val activity = MworoziJson.decodeFromString<NationalActivityDto>(
            """{"period":"6 months","silent":[{"district":"Gicumbi","farms":10,"days30":3,"days60":2,"days90":1}],
              "silentFarms":[{"code":"PF-2","farm":"Valley","days":null}],
              "gaps":[{"kind":"Health reports open for more than 7 days","count":2,"detail":"Nobody closed them.","link":"/dashboard/health"}]}""",
        )
        assertNull(activity.silentFarms.single().days)
        assertEquals(2, activity.gaps.single().count)

        val pulse = MworoziJson.decodeFromString<NationalPulseDto>(
            """{"thisWeek":[{"label":"Registrations","value":4,"previous":6,"link":"/dashboard/registrations"}],
              "districts":[{"district":"Gicumbi","province":null,"farms":10,"recording":4,"openAlerts":1}]}""",
        )
        assertEquals(6, pulse.thisWeek.single().previous)
    }

    @Test
    fun mapsServerLinksToAppPagesAndFormatsNumbers() {
        assertEquals(NATIONAL_REGISTRATIONS, nationalPageForLink("/dashboard/registrations"))
        assertEquals("$NATIONAL_REGISTRATIONS:REG-1", nationalPageForLink("/dashboard/registrations?review=REG-1"))
        assertEquals("$NATIONAL_SECTOR:poultry", nationalPageForLink("/dashboard/sectors/poultry"))
        assertEquals("$NATIONAL_MOVEMENTS:apiculture", nationalPageForLink("/dashboard/movements?category=apiculture"))
        assertEquals("$NATIONAL_MAP:district=Nyarugenge Town", nationalPageForLink("/dashboard/map?district=Nyarugenge%20Town"))
        assertEquals(NATIONAL_HEALTH, nationalPageForLink("/dashboard/health"))
        assertEquals("$NATIONAL_MEMBER:REG-9", nationalPageForLink("/dashboard/members/REG-9"))
        assertNull(nationalPageForLink("/dashboard/somewhere-else"))

        assertEquals("1,234,567", nationalCount(1234567))
        assertEquals("1,234.5", nationalNumber(1234.5))
        assertEquals("12", nationalNumber(12.0))
        assertEquals("21 Oct 2026", nationalDate("2026-10-21"))
    }
}
