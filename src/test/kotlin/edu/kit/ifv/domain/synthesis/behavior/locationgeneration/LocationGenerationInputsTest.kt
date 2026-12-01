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
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
