package edu.kit.ifv.domain.shared.location.generator

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimpleLocationIdGeneratorTest {
    private val zone = ZoneId(7)

    /** A generator that may hand out new ids; new locations are forbidden by default. */
    private fun allowedGenerator() = SimpleLocationIdGenerator().apply { allowNewLocations() }

    @Test
    fun nextContinuesAfterAdvancedId() {
        val generator = allowedGenerator()
        generator.advancePast(generator.create(ZoneId(3), 41))
        assertEquals(42, generator.next(zone).getLocalId())
        assertEquals(43, generator.next(zone).getLocalId())
    }

    @Test
    fun advanceNeverDecreasesTheCounter() {
        val generator = allowedGenerator()
        generator.advancePast(generator.create(zone, 100))
        generator.advancePast(generator.create(zone, 5))
        assertEquals(101, generator.next(zone).getLocalId())
    }

    @Test
    fun advanceBelowAlreadyGeneratedIdsHasNoEffect() {
        val generator = allowedGenerator()
        repeat(10) { generator.next(zone) }
        generator.advancePast(generator.create(zone, 3))
        assertEquals(11, generator.next(zone).getLocalId())
    }

    @Test
    fun invalidIdIsIgnored() {
        val generator = allowedGenerator()
        generator.advancePast(LocationId.INVALID)
        assertEquals(1, generator.next(zone).getLocalId())
    }

    @Test
    fun generatedIdsAreNeverTheZoneId() {
        val generator = allowedGenerator()
        val id = generator.next(zone)
        assertFalse(id.containsOnlyZone())
        assertTrue(generator.create(zone).containsOnlyZone())
    }
}

class NewLocationScopeTest {
    private val zone = ZoneId(7)

    @Test
    fun nextIsForbiddenOutsideTheScope() {
        val generator = SimpleLocationIdGenerator()
        generator.forbidNewLocations()
        assertFailsWith<IllegalStateException> { generator.next(zone) }
        generator.allowNewLocations()
        assertEquals(1, generator.next(zone).getLocalId())
    }

    @Test
    fun loadingAndExplicitIdsStayPossibleWhileForbidden() {
        val generator = SimpleLocationIdGenerator()
        generator.forbidNewLocations()
        val loaded = generator.create(zone, 9)
        generator.advancePast(loaded)
        generator.allowNewLocations()
        assertEquals(10, generator.next(zone).getLocalId())
    }

    @Test
    fun withNewLocationsRestoresTheForbiddenState() {
        val generator = SimpleLocationIdGenerator()
        generator.forbidNewLocations()
        val id = generator.withNewLocations { generator.next(zone) }
        assertEquals(1, id.getLocalId())
        assertFalse(generator.newLocationsAllowed)
    }

    @Test
    fun withNewLocationsRestoresTheStateWhenTheBlockThrows() {
        val generator = SimpleLocationIdGenerator()
        generator.forbidNewLocations()
        assertFailsWith<IllegalArgumentException> {
            generator.withNewLocations { throw IllegalArgumentException("boom") }
        }
        assertFalse(generator.newLocationsAllowed)
    }

    @Test
    fun newLocationsAreForbiddenByDefault() {
        val generator = SimpleLocationIdGenerator()
        assertFalse(generator.newLocationsAllowed)
        assertFailsWith<IllegalStateException> { generator.next(zone) }
    }

    @Test
    fun withNewLocationsKeepsAnAllowedStateAllowed() {
        val generator = SimpleLocationIdGenerator()
        generator.allowNewLocations()
        generator.withNewLocations { generator.next(zone) }
        assertTrue(generator.newLocationsAllowed)
    }
}
