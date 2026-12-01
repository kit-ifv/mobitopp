package edu.kit.ifv.domain.simulation.behavior.destinationchoice

import edu.kit.ifv.TestZone
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationIndex
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.centroidAsLocation
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.mobitopp.discretechoice.models.FixedChoiceModel
import edu.kit.ifv.mobitopp.discretechoice.models.RandomChoiceModel
import edu.kit.ifv.units.share
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpportunityDestinationChoiceTest {
    private val zone = TestZone(3)
    private val emptyZone = TestZone(4)
    private val centroid = zone.centroidAsLocation()
    private val emptyCentroid = emptyZone.centroidAsLocation()

    private fun opportunity(localId: Long, attractivity: Double, purpose: ActivityType = LegacyActivityType.WORK) =
        OpportunityLocation(
            StandardLocation(
                LocationId.create(zone.zoneId, localId),
                PointCreator.createWGS(8.4, 49.0 + localId / 1000.0),
                zone,
                RoadAccess(localId, 0.5.share()),
            ),
            purpose,
            attractivity,
        )

    private val unattractive = opportunity(1, 1.0)
    private val attractive = opportunity(2, 99.0)
    private val school = opportunity(3, 1000.0, LegacyActivityType.EDUCATION_PRIMARY)
    private val index = LocationIndex.of<ActivityType>(
        listOf(centroid, emptyCentroid, unattractive, attractive, school),
    )

    /** The characteristics are not used, the purpose is given by [purposeOf]. */
    private val characteristics = object : DestinationChoiceCharacteristics {
        override val person get() = error("not used")
        override val time get() = error("not used")
        override val origin get() = error("not used")
    }

    private fun choice(vararg zones: StandardLocation, purpose: ActivityType = LegacyActivityType.WORK) =
        RandomChoiceModel<LocationId, DestinationChoiceCharacteristics>("zones", zones.map { it.id }.toSet())
            .withOpportunityChoice(index) { purpose }

    private fun draws(
        model: FixedChoiceModel<LocationId, DestinationChoiceCharacteristics>,
        n: Int = 1000,
    ): List<LocationId> {
        val random = Random(42)
        return List(n) { context(characteristics, random) { model.select() } }
    }

    @Test
    fun `selects an opportunity of the purpose in the chosen zone weighted by attractivity`() {
        val counts = draws(choice(centroid)).groupingBy { it }.eachCount()

        assertEquals(setOf(unattractive.id, attractive.id), counts.keys)
        assertTrue(counts.getValue(attractive.id) > 900, "attractive drawn ${counts[attractive.id]} times")
    }

    @Test
    fun `uses the purpose of the trip`() {
        assertEquals(setOf(school.id), draws(choice(centroid, purpose = LegacyActivityType.EDUCATION_PRIMARY)).toSet())
    }

    @Test
    fun `keeps the zone if it has no opportunity of the purpose`() {
        assertEquals(setOf(emptyCentroid.id), draws(choice(emptyCentroid), n = 10).toSet())
    }

    @Test
    fun `keeps a selection that is already a specific location`() {
        assertEquals(setOf(unattractive.id), draws(choice(unattractive), n = 10).toSet())
    }

    @Test
    fun `selecting from given choices also selects an opportunity`() {
        val model = choice(emptyCentroid)
        val selected = context(characteristics, Random(1)) { model.select(setOf(centroid.id)) }

        assertTrue(selected in setOf(unattractive.id, attractive.id))
    }
}
