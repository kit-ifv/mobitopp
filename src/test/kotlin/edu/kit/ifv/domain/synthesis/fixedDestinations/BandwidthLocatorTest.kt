@file:Suppress("FunctionNameMaxLength")

package edu.kit.ifv.domain.synthesis.fixedDestinations
import edu.kit.ifv.ZoneTestAttributesFake
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.Location
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.toLocationId
import edu.kit.ifv.domain.shared.location.zone.MaximalZone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.synthesis.ControllableAttractiveness
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.bandwidth.BandwidthLocator
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.bandwidth.BandwidthParameters
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.bandwidth.LocationAlternative
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.bandwidth.standardBandwidthChoiceModel
import edu.kit.ifv.domain.synthesis.householdgeneration.SynthesisTest
import edu.kit.ifv.mobitopp.discretechoice.selection.SelectionFunction
import edu.kit.ifv.units.kilometers
import edu.kit.ifv.utils.WithMetric
import edu.kit.ifv.utils.discardMetric
import org.junit.jupiter.api.Test
import kotlin.math.E
import kotlin.test.BeforeTest
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class BandwidthLocatorTest : SynthesisTest() {
    private val testZone = MaximalZone(LocationId.create(ZoneId(1L)), ZoneTestAttributesFake())
    private val myActivityType = object : ActivityType {
        override val description: String = "A test Activity"
        override val code: Int = 42
    }
    private lateinit var attractivenessModel: ControllableAttractiveness

    private fun MaximalZone.spawnUTM(id: Long, eOffset: Number, nOffset: Number): StandardLocation =
        StandardLocation(
            LocationId.create(this.zoneId, id),
            Location.utm(LocationId.create(this.zoneId, id), 500000.0 + eOffset.toDouble(), 5000000.0 + nOffset.toDouble()).position,
            this,
            RoadAccess.INVALID,
        )

    @BeforeTest
    fun setup() {
        attractivenessModel = ControllableAttractiveness()
        attractivenessModel[testZone.id, myActivityType] = E
    }

    @Test
    fun testProperExtraction() {
        val home = testZone.spawnUTM(0, 0, 0)
        val loc1 = testZone.spawnUTM(1, 0, 1000)
        val loc2 = testZone.spawnUTM(2, 0, 2000)
        val loc3 = testZone.spawnUTM(3, 0, 3000)
        val loc4 = testZone.spawnUTM(4, 0, 4000)
        val loc5 = testZone.spawnUTM(5, 0, 5000)
        val loc6 = testZone.spawnUTM(6, 0, 6000)
        val loc7 = testZone.spawnUTM(7, 0, 7000)

        val locations = listOf(loc1, loc2, loc3, loc4, loc5, loc6, loc7)
        val locationsWithHome = listOf(home, loc1, loc2, loc3, loc4, loc5, loc6, loc7)
        val locationsToId = locationsWithHome.associateBy { it.id }
        val hh = home.createHousehold(Attrs::copy) {
            person {
                Attrs(
                    10,
                    Sex.MALE,
                    3.kilometers,
                )
            }

            person {
                Attrs(
                    10,
                    Sex.MALE,
                    42.kilometers,
                )
            }
        }
        val person = hh[0]
        val person2 = hh[1]

        val parameters = BandwidthParameters(
            poleRadius = 1.5.kilometers,
            bDistance = 1.0,
            aDistance = 1.0,
        )
        // To avoid randomness, we overwrite the selection function to pick the maximum utility instead.
        val model = standardBandwidthChoiceModel.build(parameters).copy(
            selectionFunction = SelectionFunction { o, _ -> o.maxBy { it.value }.key },
        )
        val locator = BandwidthLocator<Attrs>(
            distanceMetric = { id1, id2 -> locationsToId[id1]?.distance(locationsToId[id2]!!) ?: 0.kilometers},
            locationResolver = { id ->
                locationsWithHome.find { id == it.id } ?: throw Exception("Unknown location $id")
            },
            locations,
            attractivenessModel,
            myActivityType,
            parameters = parameters,
            model = model,
        )

        val output = locator.validTargetsForAgent(person).discardMetric()
        assertContentEquals(output, listOf(loc2.id, loc3.id, loc4.id))

        val location = locator.locate(person)
        assertEquals(location, loc2.id)

        val otherParameters = BandwidthParameters(
            poleRadius = 0.kilometers,
            bDistance = 1.0,
            aDistance = 1.0,
        )
        val model2 = standardBandwidthChoiceModel.build(otherParameters).copy(
            selectionFunction = SelectionFunction { o, _ -> o.maxBy { it.value }.key },
        )

        locator.parameters = otherParameters
        locator.model = model2

        val location2 = locator.locate(person2)
        assertEquals(loc1.id, location2)
    }

    @Test
    fun testBandwidthDiscreteChoiceModel() {
        val parameters = BandwidthParameters(
            poleRadius = 2.5.kilometers,
            bDistance = 1.0,
            aDistance = 1.0,
        )
        val loc1 = testZone.spawnFakeLoc(1)
        val loc2 = testZone.spawnFakeLoc(2)
        val loc3 = testZone.spawnFakeLoc(3)

        val model = standardBandwidthChoiceModel.build(parameters)
        val sit1 = WithMetric(loc1.id, 1.kilometers)
        val sit2 = WithMetric(loc2.id, 2.kilometers)
        val sit3 = WithMetric(loc3.id, 3.kilometers)

        context(LocationAlternative(attractivenessModel, myActivityType)) {
            assertEquals(1.0, model.utility(sit1))
            assertEquals(0.5, model.utility(sit2))
            assertEquals(1.0 / 3, model.utility(sit3))
        }

        val otherParameters = BandwidthParameters(
            poleRadius = 2.5.kilometers,
            bDistance = 1.5,
            aDistance = 2.0,
        )
        val model2 = standardBandwidthChoiceModel.build(otherParameters)
        context(LocationAlternative(attractivenessModel, myActivityType)) {
            assertEquals(1.0 / 1.5, model2.utility(sit1))
            assertEquals(1.0 / 6.0, model2.utility(sit2))
            assertEquals(1.0 / (1.5 * 9), model2.utility(sit3))
        }
    }
}
