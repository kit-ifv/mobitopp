package edu.kit.ifv.domain.synthesis.behavior.locationgeneration

import edu.kit.ifv.domain.shared.behavior.Attractiveness
import edu.kit.ifv.domain.shared.behavior.AttractivenessModel
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.PurposeWeights
import org.locationtech.jts.geom.Point
import kotlin.io.path.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class LocationGenerationInputsTest {

    @Test
    fun `weights are read per purpose from csv`() {
        val weights = PurposeWeights.fromCsv(
            Path("src/test/resources/synthesis/opportunity_weights_landuse.csv"),
            purposeDecoder = { it },
            typeDecoder = String::toInt,
        )

        assertEquals(1.0, weights.weight("HOME", 11100))
        assertEquals(0.5, weights.weight("HOME", 11210))
        assertEquals(0.0, weights.weight("HOME", 99999))
        assertEquals(0.0, weights.weight("UNKNOWN", 11100))
    }

    @Test
    fun `amount is attractiveness divided by average size, at least one in attractive zones`() {
        val zone = object : Zone<Unit> {
            override val id = LocationId.create(1.toZoneId())
            override val attributes = Unit
            override val centroidLocation: Point get() = error("not needed")
        }
        val attractiveness = mapOf(LegacyActivityType.WORK to 250.0, LegacyActivityType.SHOPPING to 0.1)
        val model = AttractivenessModel { _, type -> Attractiveness(attractiveness[type] ?: 0.0) }
        val amount = NumberOfLocationsModel.fromUniformAttractiveness(model) { 100.0 }

        assertEquals(3, amount.amount(zone, LegacyActivityType.WORK))
        assertEquals(1, amount.amount(zone, LegacyActivityType.SHOPPING))
        assertEquals(0, amount.amount(zone, LegacyActivityType.LEISURE))
        // the zone attractivity is shared by its locations
        assertEquals(250.0 / 3, amount.averageAttractivityPerLocation(zone, LegacyActivityType.WORK))
        assertEquals(0.1, amount.averageAttractivityPerLocation(zone, LegacyActivityType.SHOPPING))
        assertEquals(0.0, amount.averageAttractivityPerLocation(zone, LegacyActivityType.LEISURE))
    }

    private fun zone(id: Int) = object : Zone<Unit> {
        override val id = LocationId.create(id.toZoneId())
        override val attributes = Unit
        override val centroidLocation: Point get() = error("not needed")
    }

    private val zone = zone(1)

    /** WORK 1000 (10 locations of average size 100), SHOPPING 120 (one location), LEISURE 0 (no location). */
    private val attractiveness = AttractivenessModel { _, type ->
        Attractiveness(
            mapOf(LegacyActivityType.WORK to 1000.0, LegacyActivityType.SHOPPING to 120.0)[type] ?: 0.0,
        )
    }

    private fun logNormal(stdDev: Double, seed: Long = 42) = NumberOfLocationsModel.fromLogNormalAttractiveness(
        attractiveness,
        averageSize = { 100.0 },
        stdDev = stdDev,
        zoneRandomProvider = { _: Zone<Unit> -> Random(seed) },
    )

    @Test
    fun `uniform sizes share the zone attractivity equally`() {
        val model = NumberOfLocationsModel.fromUniformAttractiveness(attractiveness) { 100.0 }

        assertEquals(List(10) { 100.0 }, model.locationAttractivities(zone, LegacyActivityType.WORK))
        assertEquals(listOf(120.0), model.locationAttractivities(zone, LegacyActivityType.SHOPPING))
        assertEquals(emptyList(), model.locationAttractivities(zone, LegacyActivityType.LEISURE))
    }

    @Test
    fun `log-normal sizes differ, but sum up to the zone attractivity`() {
        val sizes = logNormal(stdDev = 0.5).locationAttractivities(zone, LegacyActivityType.WORK)

        assertEquals(10, sizes.size)
        assertEquals(1000.0, sizes.sum(), 1e-9)
        assertTrue(sizes.all { it > 0.0 })
        assertTrue(sizes.toSet().size == sizes.size, "all sizes differ: $sizes")
        // the number of locations is the same as with uniform sizes
        assertEquals(10, logNormal(stdDev = 0.5).amount(zone, LegacyActivityType.WORK))
    }

    @Test
    fun `log-normal sizes keep small attractivities and are not rounded`() {
        val small = AttractivenessModel { _, _ -> Attractiveness(2.4) }
        val model = NumberOfLocationsModel.fromLogNormalAttractiveness(
            small,
            averageSize = { 0.5 },
            zoneRandomProvider = { _: Zone<Unit> -> Random(1) },
        )

        val sizes = model.locationAttractivities(zone, LegacyActivityType.WORK)

        assertEquals(5, sizes.size)
        assertEquals(2.4, sizes.sum(), 1e-9)
        assertTrue(sizes.all { it > 0.0 }, "no location without attractivity: $sizes")
    }

    @Test
    fun `a larger standard deviation spreads the sizes more, zero gives uniform sizes`() {
        fun spread(stdDev: Double) = logNormal(stdDev).locationAttractivities(zone, LegacyActivityType.WORK)
            .let { it.max() / it.min() }

        logNormal(stdDev = 0.0).locationAttractivities(zone, LegacyActivityType.WORK)
            .forEach { assertEquals(100.0, it, 1e-9) }
        assertTrue(spread(0.25) < spread(1.0))
    }

    @Test
    fun `log-normal sizes of one and no location`() {
        val model = logNormal(stdDev = 0.5)

        assertEquals(listOf(120.0), model.locationAttractivities(zone, LegacyActivityType.SHOPPING))
        assertEquals(emptyList(), model.locationAttractivities(zone, LegacyActivityType.LEISURE))
    }

    @Test
    fun `log-normal sizes are reproducible and take one random number of the zone per request`() {
        val zoneRandoms = mutableMapOf<Zone<Unit>, Random>()
        fun model() = NumberOfLocationsModel.fromLogNormalAttractiveness(
            attractiveness,
            averageSize = { 100.0 },
            stdDev = 0.5,
            zoneRandomProvider = { z: Zone<Unit> -> zoneRandoms.getOrPut(z) { Random(7) } },
        )
        val first = model().locationAttractivities(zone, LegacyActivityType.WORK)
        zoneRandoms.clear()
        assertEquals(first, model().locationAttractivities(zone, LegacyActivityType.WORK))

        // also zones with one or no location take one number, so the attractivities do not shift the random numbers
        zoneRandoms.clear()
        val model = model()
        model.locationAttractivities(zone, LegacyActivityType.SHOPPING)
        model.locationAttractivities(zone, LegacyActivityType.LEISURE)
        val expected = Random(7).also {
            it.nextLong()
            it.nextLong()
        }.nextLong()
        assertEquals(expected, zoneRandoms.getValue(zone).nextLong())
    }

    @Test
    fun `a negative standard deviation is rejected`() {
        assertFails { logNormal(stdDev = -0.1) }
    }
}
