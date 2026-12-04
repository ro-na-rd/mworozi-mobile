package rw.mworozi.mobile.ui

import rw.mworozi.mobile.net.AssociationLocationDto
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AssociationDashboardTest {
    @Test
    fun mapLocationsRequireRealCoordinates() {
        assertTrue(AssociationLocationDto(latitude = -1.95, longitude = 30.05).hasCoordinates())
        assertFalse(AssociationLocationDto().hasCoordinates())
        assertFalse(AssociationLocationDto(latitude = 91.0, longitude = 30.05).hasCoordinates())
        assertFalse(AssociationLocationDto(latitude = -1.95, longitude = 181.0).hasCoordinates())
    }
}
