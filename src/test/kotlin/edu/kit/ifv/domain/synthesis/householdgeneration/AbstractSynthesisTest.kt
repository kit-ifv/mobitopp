package edu.kit.ifv.domain.synthesis.householdgeneration
import edu.kit.ifv.TestZone
import edu.kit.ifv.domain.shared.enums.household.HouseholdType
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.synthesis.SynthesisHousehold
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributesImpl
import edu.kit.ifv.domain.synthesis.attributes.person.HasCommuteDistance
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.HouseholdFactory
import edu.kit.ifv.domain.synthesis.behavior.SmallestSurveyPerson
import edu.kit.ifv.domain.synthesis.behavior.SurveyHousehold
import edu.kit.ifv.domain.synthesis.behavior.SurveyPerson
import edu.kit.ifv.units.Currency
import edu.kit.ifv.units.Distance
import edu.kit.ifv.units.euros
import edu.kit.ifv.units.kilometers
import org.junit.jupiter.api.Assertions.assertEquals
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import kotlin.test.Test

class ToolTest : SynthesisTest() {
    val zone1 = TestZone(1)

    @Test
    fun checkHouseholdCreation() {
        val firstAge = 10
        val firstSex = Sex.MALE
        val secondAge = 42
        val secondSex = Sex.FEMALE
        val household = createHousehold<MinimumPersonAttributes> {
            person {
                Attrs(
                    firstAge,
                    firstSex,
                )
            }
            person {
                Attrs(
                    secondAge,
                    secondSex,
                )
            }
        }
        assertEquals(2, household.size)
        val firstPerson = household.members[0]
        assertEquals(firstAge, firstPerson.age)
        assertEquals(firstSex, firstPerson.sex)

        val secondPerson = household.members[1]
        assertEquals(secondAge, secondPerson.age)
        assertEquals(secondSex, secondPerson.sex)
    }
}

open class SynthesisTest {

    protected fun <T : MinimumPersonAttributes> createHousehold(
        lambda: HouseholdBuilder<T>.() -> Unit,
    ): SurveyHousehold<MinimumHouseholdAttributes, T> {
        val builder = HouseholdBuilder<T>()
        builder.apply(lambda)
        return builder.createHousehold()
    }

    /**
     * Spawn in a synthesis household, if you happen to have a location at hand where the household should be.
     */
    protected fun <T : MinimumPersonAttributes> StandardLocation.createHousehold(
        copier: (T) -> T,
        lambda: HouseholdBuilder<T>.() -> Unit,
    ): SynthesisHousehold<MinimumHouseholdAttributes, T> {
        val builder = HouseholdBuilder<T>()
        builder.apply(lambda)
        val createHousehold = builder.createHousehold()
        val synthesisHousehold = HouseholdFactory({ a: MinimumHouseholdAttributes ->
            MinimumHouseholdAttributesImpl(
                a.income,
                a.type,
                a.location,
            ) as MinimumHouseholdAttributes
        }, copier).createFrom(createHousehold)
        synthesisHousehold.attributes.location = this.id
        return synthesisHousehold
    }

    protected fun Zone<HasRegionType>.spawnFakeLoc(id: Long = LocationId.next(this).getLocalId()): StandardLocation {
        val point: Point = GeometryFactory().createPoint(Coordinate(counter, counter)).also { counter++ }
        return StandardLocation(LocationId.create(this.zoneId, id), point, this, RoadAccess.INVALID)
    }

    private var counter: Double = .0

    protected fun Zone<HasRegionType>.spawnLocation(
        id: LocationId = LocationId.withNewLocations { LocationId.next(this.zoneId) },
        coordinate: Point,
    ): StandardLocation = StandardLocation(id, coordinate, this, RoadAccess.INVALID)

    private data class HAttrs(
        override val income: Currency = 1.euros,
        override val type: HouseholdType = HouseholdType.UNDEFINED,
        override var location: LocationId = StandardLocation.LOCATION_UNKNOWN.id,
    ) : MinimumHouseholdAttributes

    protected data class Attrs(
        override val age: Int,
        override val sex: Sex,
        override val distanceWork: Distance = (-999).kilometers,

    ) : MinimumPersonAttributes,
        HasCommuteDistance

    protected class HouseholdBuilder<T : MinimumPersonAttributes> {
        var id: Long = 0
        var income = 0.euros
        val members: MutableList<SurveyPerson<T>> = mutableListOf()

        var attributeSpawner: () -> MinimumHouseholdAttributes = {
            HAttrs()
        }

        inner class PersonBuilder {
            var sex: Sex = Sex.MALE
            var age: Int = 0
            lateinit var information: () -> T
            fun toPerson(): SurveyPerson<T> = SmallestSurveyPerson(-1, attributes = information())
        }

        fun person(lambda: () -> T): SmallestSurveyPerson<T> {
            val smallestSurveyPerson =
                SmallestSurveyPerson(personId = members.size + 1, attributes = lambda())
            members.add(smallestSurveyPerson)
            return smallestSurveyPerson
        }

        fun createHousehold(): SurveyHousehold<MinimumHouseholdAttributes, T> =
            SurveyHousehold(id, members, attributeSpawner())
    }
}
