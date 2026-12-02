package edu.kit.ifv.domain.synthesis

import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class SeededProviderZoneTest {
    private fun provider() =
        SeededProvider<MinimumHouseholdAttributes, MinimumPersonAttributes>(42L) { seed, _ -> Random(seed) }

    @Test
    fun `zones get one generator from seed and zone id`() {
        val provider = provider()
        val zone = 7.toZoneId()

        assertSame(provider.provideFor(zone), provider.provideFor(zone))
        assertNotSame(provider.provideFor(zone), provider.provideFor(8.toZoneId()))
        assertEquals(Random(42L + 7).nextLong(), provider().provideFor(zone).nextLong())
    }
}
