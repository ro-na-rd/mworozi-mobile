package rw.mworozi.mobile.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecordRulesTest {

    private val today = LocalDate.now().toString()

    @Test
    fun acceptsAValidRecord() {
        assertTrue(RecordRules.problems(RecordKind.MORTALITY, today, "3", "").isEmpty())
        assertTrue(RecordRules.problems(RecordKind.WATER, "2026-11-01", "0", "").isEmpty()) // zero is a real record
    }

    @Test
    fun rejectsABadDate() {
        assertEquals(1, RecordRules.problems(RecordKind.FEED, "20/11/2026", "5", "", mapOf("feedType" to "Layer mash")).size)
        assertEquals(1, RecordRules.problems(RecordKind.FEED, "2026-02-30", "5", "", mapOf("feedType" to "Layer mash")).size) // not a real day
    }

    @Test
    fun rejectsAFutureDate() {
        val tomorrow = LocalDate.now().plusDays(1).toString()
        assertEquals(1, RecordRules.problems(RecordKind.WATER, tomorrow, "5", "").size)
    }

    @Test
    fun rejectsAQuantityThatIsNotAPositiveNumber() {
        assertEquals(1, RecordRules.problems(RecordKind.WATER, today, "", "").size)
        assertEquals(1, RecordRules.problems(RecordKind.WATER, today, "-2", "").size)
        assertEquals(1, RecordRules.problems(RecordKind.WATER, today, "many", "").size)
    }

    @Test
    fun countedKindsNeedWholeNumbers() {
        assertEquals(1, RecordRules.problems(RecordKind.MORTALITY, today, "2.5", "").size)
        assertTrue(RecordRules.problems(RecordKind.MORTALITY, today, "2", "").isEmpty())
        assertTrue(RecordRules.problems(RecordKind.MORTALITY, today, "1,200", "").isEmpty()) // thousands separator
    }

    @Test
    fun feedNeedsAFeedType() {
        assertEquals(1, RecordRules.problems(RecordKind.FEED, today, "40", "").size)
        assertTrue(RecordRules.problems(RecordKind.FEED, today, "40", "", mapOf("feedType" to "Layer mash")).isEmpty())
    }

    @Test
    fun weightNeedsChicksWeighed() {
        assertEquals(1, RecordRules.problems(RecordKind.WEIGHT, today, "1.4", "").size)
        assertTrue(RecordRules.problems(RecordKind.WEIGHT, today, "1.4", "", mapOf("chicksWeighed" to "20")).isEmpty())
    }

    @Test
    fun needsAKind() {
        assertEquals(1, RecordRules.problems(null, today, "1", "").size)
    }

    @Test
    fun detailsMatchWhatTheWebSends() {
        assertEquals(
            """{"cause":"Heat stress"}""",
            RecordRules.detailsJson(RecordKind.MORTALITY, mapOf("cause" to "Heat stress")).toString(),
        )
        assertEquals(
            """{"chicksWeighed":20}""",
            RecordRules.detailsJson(RecordKind.WEIGHT, mapOf("chicksWeighed" to "20")).toString(),
        )
        assertEquals(
            """{"timeOfDay":"Morning","humidity":60.0}""",
            RecordRules.detailsJson(RecordKind.TEMPERATURE, mapOf("timeOfDay" to "Morning", "humidity" to "60")).toString(),
        )
        assertEquals("{}", RecordRules.detailsJson(RecordKind.WATER, emptyMap()).toString())
    }

    @Test
    fun summaryShowsWholeNumbersWithoutDecimals() {
        assertEquals("Deaths: 3", RecordRules.summary(RecordKind.MORTALITY, 3.0))
        assertEquals("Feed: 12.5", RecordRules.summary(RecordKind.FEED, 12.5))
    }

    @Test
    fun layerOnlyKindsAreEggsAndTemperature() {
        assertTrue(RecordKind.EGGS.layersOnly)
        assertTrue(RecordKind.TEMPERATURE.layersOnly)
        assertFalse(RecordKind.MORTALITY.layersOnly)
        assertEquals(null, RecordKind.fromCode("SALE")) // sales come with the sales screen
    }
}

class PoultryRulesTest {

    @Test
    fun flockFarmsAreLayerDualAndIndigenous() {
        assertTrue(keepsFlocks("layer"))
        assertTrue(keepsFlocks("dual"))
        assertFalse(keepsFlocks("broiler"))
        assertTrue(isPoultry("turkey"))
        assertFalse(isPoultry("piggery"))
    }

    @Test
    fun suggestedFeedFollowsAge() {
        assertEquals("Broiler starter", suggestedFeed(layer = false, ageDays = 7))
        assertEquals("Broiler finisher", suggestedFeed(layer = false, ageDays = 30))
        assertEquals("Chick mash", suggestedFeed(layer = true, ageDays = 20))
        assertEquals("Layer mash", suggestedFeed(layer = true, ageDays = 500))
    }
}
