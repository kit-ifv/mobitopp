@file:Suppress("FunctionNameMaxLength")

package edu.kit.ifv.domain.synthesis.fixedDestinations.communityBased
import edu.kit.ifv.utils.assertNotContains
import edu.kit.ifv.TestZone
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommunityBasedGroupLocator
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommunityNumber
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommuterDemandsMatrix
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.TrivialDemands
import edu.kit.ifv.domain.synthesis.fixedDestinations.AsymmetricMockDistance
import edu.kit.ifv.domain.synthesis.householdgeneration.SynthesisTest
import edu.kit.ifv.utils.ConsoleCaptor
import org.junit.jupiter.api.assertThrows
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CommunityGroupLocatorTest : SynthesisTest() {
    private val testZone1 = TestZone(1)
    private val testZone2 = TestZone(2)
    private val testZone3 = TestZone(3)

    private val home1 = testZone1.spawnFakeLoc(1)
    private val home2 = testZone2.spawnFakeLoc(2)

    private val work1 = testZone1.spawnFakeLoc(3)
    private val work2 = testZone2.spawnFakeLoc(4)
    private val work3 = testZone3.spawnFakeLoc(5)

    private val household1 = home1.createHousehold(Attrs::copy) {
        person {
            Attrs(
                10,
                Sex.MALE,
            )
        }
    }
    private val household2 = home2.createHousehold(Attrs::copy) {
        person {
            Attrs(
                20,
                Sex.MALE,
            )
        }
    }
    private val person1 = household1[0]
    private val person2 = household2[0]
    private val c1 = CommunityNumber(1)
    private val c2 = CommunityNumber(2)
    private val c3 = CommunityNumber(3)
    private val zoneCommunityMapping: Map<ZoneId, CommunityNumber> = mapOf(
        testZone1.zoneId to c1,
        testZone2.zoneId to c2,
        testZone3.zoneId to c3,

    )
    private lateinit var metric: AsymmetricMockDistance
    private lateinit var demand: CommuterDemandsMatrix
    private lateinit var strategy: TrivialDemands<MinimumPersonAttributes>

    @BeforeTest
    fun setup() {
        metric = AsymmetricMockDistance()
        demand = CommuterDemandsMatrix(converter = { zoneCommunityMapping.getValue(it.zoneId) })
        strategy = TrivialDemands(metric)
    }

    @Test
    fun noDemandPromptsErrorMessage() {
        val exception = assertThrows<IllegalArgumentException> {
            val locator = CommunityBasedGroupLocator(demand, strategy, listOf(work3.id))
            locator.match(listOf(person1, person2))
        }
        assertContains(exception.message!!, c1.toString())
        assertContains(exception.message!!, c2.toString())
    }

    @Test
    fun specialMissingDemandPromptsErrorMessage() {
        demand[c2, c2] = 1.0
        val exception = assertThrows<IllegalArgumentException> {
            val locator = CommunityBasedGroupLocator(demand, strategy, listOf(work3.id))
            locator.match(listOf(person1, person2))
        }
        assertContains(exception.message!!, c1.toString())
        assertNotContains(exception.message!!, c2.toString())
    }

    @Test
    fun noFittingLocationsPromptsErrorMessage() {
        demand[c1, c1] = 1.0
        demand[c2, c2] = 1.0
        val location = testZone1.spawnFakeLoc(0)
        val exception = assertThrows<IllegalArgumentException> {
            val locator = CommunityBasedGroupLocator(demand, strategy, listOf(location.id))
            locator.match(listOf(person1, person2))
        }
        assertNotContains(exception.message!!, c1.toString())
        assertContains(exception.message!!, c2.toString())
    }

    @Test
    fun assignmentByTriviality() {
        demand[c1, c1] = 1.0
        demand[c1, c3] = 1.0
        demand[c2, c2] = 1.0

        val locator = CommunityBasedGroupLocator(demand, strategy, listOf(work1.id, work2.id, work3.id))

        metric[home1.id, work1.id] = 1.0
        metric[home1.id, work2.id] = 0.0
        metric[home1.id, work3.id] = 0.5

        val output = context(household1.attributes.location) { locator.match(person1)[0] }
        // The output should be location 3, as location 2 is in a community that has no saturated demand
        assertEquals(work3.id, output)
    }

    @Test
    fun trivialAssignRespectsSaturation() {
        demand[c1, c1] = 1.0
        demand[c1, c3] = 1.0
        demand[c2, c2] = 1.0

        val locator = CommunityBasedGroupLocator(demand, strategy, listOf(work1.id, work2.id, work3.id))

        metric[home1.id, work1.id] = 1.0
        metric[home1.id, work2.id] = 0.0
        metric[home1.id, work3.id] = 0.5

        val mimicHousehold = home1.createHousehold(Attrs::copy) {
            person {
                Attrs(10, Sex.MALE)
            }
        }
        val mimicPerson = mimicHousehold[0]
        assertNotEquals(mimicPerson, person1)
        assertEquals(mimicPerson.age, person1.age)
        assertEquals(mimicPerson.sex, person1.sex)
        val output = context(household1.attributes.location) {
            locator.match(person1, mimicPerson)
        }

        assertEquals(2, output.size)

        val firstOutput = output[0]
        val secondOutput = output[1]
        assertEquals(work3.id, firstOutput)
        assertEquals(work1.id, secondOutput)
    }

    @Test
    fun oversaturation() {
        demand[c2, c2] = 1.0
        demand[c2, c3] = 1.0
        demand[c1, c1] = 1.0

        metric[home2.id, work2.id] = 1.0
        metric[home2.id, work3.id] = 2.5

        val captor = ConsoleCaptor()
        val locator = CommunityBasedGroupLocator(demand, strategy, listOf(work1.id, work2.id, work3.id))
        val output = locator.match(person2, person1, person2, person2, person1)

        val consoleOutput = captor.getText()
        assertContains(
            consoleOutput,
            "(3) to be assigned in community CommunityNumber(int=2)",
        )

        assertContains(
            consoleOutput,
            "(2) to be assigned in community CommunityNumber(int=1)",
        )
        assertEquals(work2.id, output[0])
        assertEquals(work3.id, output[1])
        assertEquals(work2.id, output[2])
        assertEquals(work1.id, output[3])
        assertEquals(work1.id, output[4])
    }
}
