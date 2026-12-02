package edu.kit.ifv.domain.synthesis

import edu.kit.ifv.TestZone
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.enums.household.HouseholdType
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationIndex
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.centroidAsLocation
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributesImpl
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.results.FixedDestinationElements
import edu.kit.ifv.domain.synthesis.results.fastcsv.writers.writeFixedDestinations
import edu.kit.ifv.units.euros
import java.io.StringWriter
import kotlin.io.path.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class PersonAttributes(override val age: Int = 30, override val sex: Sex = Sex.FEMALE) :
    MinimumPersonAttributes

class AssignOpportunitiesTest {
    private val zone1 = TestZone(1)
    private val zone2 = TestZone(2)

    private fun opportunity(zone: TestZone, localId: Long, purpose: ActivityType, attractivity: Double) =
        OpportunityLocation(
            StandardLocation.createTestLocation(LocationId.create(zone.zoneId, localId), zone),
            purpose,
            attractivity,
        )

    // zone 2 has two workplaces, only the second one is attractive; zone 1 has none
    private val unattractive = opportunity(zone2, 10, LegacyActivityType.WORK, 0.0)
    private val attractive = opportunity(zone2, 11, LegacyActivityType.WORK, 5.0)
    private val school = opportunity(zone1, 12, LegacyActivityType.EDUCATION_PRIMARY, 1.0)
    private val centroids = listOf(zone1.centroidAsLocation(), zone2.centroidAsLocation())
    private val opportunities = LocationIndex.of<ActivityType>(centroids + listOf(unattractive, attractive, school))

    /** Synthesis steps with one household of [size] persons in zone 1, each with the fixed [destinations]. */
    private fun steps(size: Int, destinations: Map<ActivityType, LocationId>) =
        SynthesisSteps<TestZone, MinimumHouseholdAttributes, MinimumPersonAttributes>(
            zones = listOf(zone1, zone2),
            initLocations = emptyList(),
            surveyHouseholds = emptyList(),
            outputDirectory = Path("unused"),
            randomProvider = SeededProvider(1L) { seed, person -> Random(seed + person.hashCode()) },
        ).apply {
            val household = SynthesisHousehold<MinimumHouseholdAttributes, MinimumPersonAttributes>(
                attributes = MinimumHouseholdAttributesImpl(1000.euros, HouseholdType.OTHER_MULTI_PERSON_HH),
            )
            repeat(size) { household.members.add(SynthesisPerson(household, 30, Sex.FEMALE, PersonAttributes())) }
            householdsByZone = mapOf(zone1 to listOf(household))
            fixedDestinations = household.members.flatMap { person ->
                destinations.map { (purpose, location) ->
                    person.fixedDestinations[purpose] = location
                    FixedDestinationElements(person, purpose, location)
                }
            }
        }

    @Test
    fun `a chosen zone is replaced by an opportunity drawn by attractivity`() {
        val steps = steps(size = 20, destinations = mapOf(LegacyActivityType.WORK to zone2.id))

        steps.assignOpportunities(opportunities)

        val persons = steps.households.single().members
        assertTrue(persons.all { it.fixedDestinations[LegacyActivityType.WORK] == attractive.id })
        assertTrue(steps.fixedDestinations.all { it.location == attractive.id })
    }

    @Test
    fun `the fixed destination output contains the opportunity and its zone`() {
        val steps = steps(size = 1, destinations = mapOf(LegacyActivityType.WORK to zone2.id))
        steps.assignOpportunities(opportunities)

        val csv = StringWriter().also { steps.fixedDestinations.writeFixedDestinations(it) }.toString().lines()

        assertEquals("personId;activityType;locationId;locationZoneId", csv.first())
        assertEquals(
            listOf(LegacyActivityType.WORK.code, attractive.id.value, zone2.zoneId.value).joinToString(";"),
            csv[1].substringAfter(";"),
        )
    }

    @Test
    fun `specific locations are kept`() {
        val steps = steps(size = 1, destinations = mapOf(LegacyActivityType.EDUCATION_PRIMARY to school.id))

        steps.assignOpportunities(opportunities)

        assertEquals(school.id, steps.fixedDestinations.single().location)
    }

    @Test
    fun `a zone without opportunity of the purpose is an error`() {
        val steps = steps(size = 1, destinations = mapOf(LegacyActivityType.WORK to zone1.id))

        val error = assertFailsWith<IllegalArgumentException> { steps.assignOpportunities(opportunities) }
        assertTrue(error.message!!.contains("WORK in zone 1, but the zone has no opportunity of WORK"), error.message)
    }

    @Test
    fun `zone centroids are the zones with opportunities of the purpose`() {
        val workZones = opportunities.centroidsOfZonesWith(LegacyActivityType.WORK)

        assertEquals(listOf(zone2.id), workZones.map { it.id })
        assertTrue(workZones.single().id.containsOnlyZone())
    }

    @Test
    fun `the index groups all locations by zone and opportunities by purpose`() {
        assertEquals(setOf(zone1.zoneId, zone2.zoneId), opportunities.zones)
        assertEquals(
            setOf<ActivityType>(LegacyActivityType.WORK, LegacyActivityType.EDUCATION_PRIMARY),
            opportunities.purposes,
        )
        assertEquals(listOf(centroids[1], unattractive, attractive), opportunities.inZone(zone2.zoneId))
        assertEquals(centroids[0], opportunities.centroid(zone1.zoneId))
        assertEquals(listOf(school), opportunities.opportunities(LegacyActivityType.EDUCATION_PRIMARY, zone1.zoneId))
        assertEquals(emptyList(), opportunities.opportunities(LegacyActivityType.WORK, zone1.zoneId))
    }

    @Test
    fun `the location repository of the synthesis contains the zone centroids`() {
        val steps = steps(size = 1, destinations = emptyMap())

        assertEquals(centroids, steps.locationRepository.elements.toList())
    }
}
