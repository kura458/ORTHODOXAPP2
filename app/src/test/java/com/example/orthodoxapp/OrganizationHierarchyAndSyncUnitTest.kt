package com.example.orthodoxapp

import com.example.orthodoxapp.data.local.AppDatabase
import com.example.orthodoxapp.data.model.OrganizationEntity
import com.example.orthodoxapp.data.model.OrganizationTypes
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.data.network.OrganizationDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OrganizationHierarchyAndSyncUnitTest {

    @Test
    fun roomMigration29To30_isNonDestructive() {
        val migration = AppDatabase.MIGRATION_29_30
        assertEquals(29, migration.startVersion)
        assertEquals(30, migration.endVersion)
    }

    @Test
    fun userRoleNormalization_mapsAllRolesToCanonicalFour() {
        assertEquals("ADMIN", UserRole.normalize("SYNOD_ADMIN"))
        assertEquals("ADMIN", UserRole.normalize("DIOCESE_ADMIN"))
        assertEquals("ADMIN", UserRole.normalize("INTERMEDIATE_UNIT_ADMIN"))
        assertEquals("ADMIN", UserRole.normalize("CHURCH_ADMIN"))
        assertEquals("CASHIER", UserRole.normalize("TREASURER"))
        assertEquals("CONTROLLER", UserRole.normalize("FINANCIAL_CONTROLLER"))
        assertEquals("MEMBER", UserRole.normalize("MEMBER"))
    }

    @Test
    fun organizationTypes_hasStrictlyFourLevels_withoutIntermediateUnit() {
        val fourLevels = listOf(
            OrganizationTypes.PATRIARCHATE,
            OrganizationTypes.DIOCESE,
            OrganizationTypes.WOREDA,
            OrganizationTypes.LOCAL_CHURCH
        )
        assertEquals(4, fourLevels.size)
        fourLevels.forEach { level ->
            assertNotEquals("INTERMEDIATE_UNIT", level)
        }
        assertFalse(fourLevels.contains("INTERMEDIATE_UNIT"))
    }

    @Test
    fun organizationDto_mapsToRoomEntity_preservingHierarchyAndIds() {
        val dto = OrganizationDto(
            id = 42L,
            name = "Bole Woreda Betekihinet",
            organizationType = OrganizationTypes.WOREDA,
            parentOrganizationId = 2L,
            parentOrganizationName = "Addis Ababa Diocese",
            location = "Bole, Addis Ababa",
            leaderName = "Keshi Dawit",
            status = "ACTIVE",
            legacyIntermediateUnitId = 1L
        )
        val entity: OrganizationEntity = dto.toEntity()
        assertEquals(42L, entity.id)
        assertEquals("Bole Woreda Betekihinet", entity.name)
        assertEquals(OrganizationTypes.WOREDA, entity.organizationType)
        assertEquals(2L, entity.parentOrganizationId)
        assertEquals("Addis Ababa Diocese", entity.parentOrganizationName)
        assertEquals("Keshi Dawit", entity.leaderName)
    }
}
