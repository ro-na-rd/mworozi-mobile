package rw.mworozi.mobile.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GeoMapTest {
    @Test
    fun rwandaBoundsAcceptLocalCoordinatesAndRejectOutsidePoints() {
        assertTrue(isWithinRwanda(-1.9403, 29.8739))
        assertFalse(isWithinRwanda(0.0, 29.8739))
        assertFalse(isWithinRwanda(-1.9403, 31.0))
    }

    @Test
    fun parsesGeoJsonPolygonCoordinatesInLatitudeLongitudeOrder() {
        val feature = Json.parseToJsonElement(
            """{"geometry":{"type":"Polygon","coordinates":[[[29.0,-2.0],[30.0,-2.0],[30.0,-1.0],[29.0,-2.0]]]}}""",
        ).jsonObject

        val ring = geoJsonOutline(feature).single()

        assertEquals(4, ring.size)
        assertEquals(29.0, ring.first().longitude)
        assertEquals(-2.0, ring.first().latitude)
    }

    @Test
    fun parsesMultiPolygonVillageBoundaries() {
        val feature = Json.parseToJsonElement(
            """{"geometry":{"type":"MultiPolygon","coordinates":[[[[29.0,-2.0],[30.0,-2.0],[30.0,-1.0]]],[[[28.0,-2.0],[29.0,-2.0],[29.0,-1.0]]]]}}""",
        ).jsonObject

        assertEquals(2, geoJsonOutline(feature).size)
    }

    @Test
    fun invalidGeoJsonDoesNotProduceAnOutline() {
        val feature = Json.parseToJsonElement(
            """{"geometry":{"type":"Polygon","coordinates":[[{"invalid":true},[30.0,-2.0],[30.0,-1.0]]]}}""",
        ).jsonObject

        assertTrue(geoJsonOutline(feature).isEmpty())
    }
}
