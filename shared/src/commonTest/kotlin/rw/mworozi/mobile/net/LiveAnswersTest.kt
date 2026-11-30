package rw.mworozi.mobile.net

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The live server (mworozi.rw) writes every field, with null for an empty one (Jackson "always"). A pen without a
 * capacity, a pig without a category or a vaccination without a due date, recorded on the web, must not stop the
 * phone from reading the farm.
 */
class LiveAnswersTest {

    private val farmWithEmptyValues = """
        {"today":"2026-11-30",
         "pens":[{"id":"p1","code":"P-01","name":null,"use":null,"capacity":null}],
         "herd":[{"tag":"RW-001","category":null,"breed":null,"sex":"F","born":null,"source":null,"pen":"P-01",
                  "weight":null,"weighedOn":null,"status":null,"dam":null,"sire":null,"due":null}],
         "semen":[],
         "services":[{"id":"s1","sow":"RW-001","date":"2026-10-01","method":null,"semen":null,"tech":null,"check":null,
                      "result":null,"expected":null,"farrowed":null,"born":null,"alive":null,"status":null}],
         "daily":[],
         "feedings":[{"id":"f1","date":"2026-11-29","pen":null,"feed":null,"kg":null,"by":null,"from":null}],
         "vaccinations":[{"id":"v1","name":"Swine fever","pen":null,"who":null,"due":null,"done":null,"by":null}],
         "weighings":[],"dewormings":[],
         "deaths":[{"id":"d1","date":"2026-11-28","pen":null,"category":null,"tag":null,"cause":null,"followUp":null,"disposal":null}],
         "concerns":[{"id":"c1","date":"2026-11-27","tag":null,"pen":null,"issue":null,"status":null,"vet":null,"action":null}],
         "alerts":[{"id":"a1","code":null,"type":null,"condition":null,"noticedOn":null,"source":null,"pigs":null,
                    "deaths":null,"vetInformed":null,"signs":null,"notes":null,"status":null}],
         "treatments":[],
         "moves":[{"id":"m1","date":"2026-11-26","type":null,"recipient":null,"recipientType":null,"phone":null,"tags":null,
                   "pigs":null,"avgKg":null,"destination":null,"doc":null,"status":null,"list":null}],
         "feeds":null,"lists":null}
    """.trimIndent()

    @Test
    fun readsAPigFarmWithEmptyValuesFromTheWeb() {
        val farm = MworoziJson.decodeFromString(PigFarmDto.serializer(), farmWithEmptyValues)
        assertEquals(1, farm.herd.size)
        assertEquals(1, farm.pens.size)
        assertEquals(0, farm.pens.single().capacity)
        assertEquals("", farm.herd.single().category)
        assertEquals(1, farm.vaccinations.size)
        assertEquals(1, farm.deaths.size)
        assertEquals(emptyList(), farm.feeds)
    }
}
