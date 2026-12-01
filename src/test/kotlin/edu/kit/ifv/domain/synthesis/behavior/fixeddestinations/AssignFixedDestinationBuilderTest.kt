package edu.kit.ifv.domain.synthesis.behavior.fixeddestinations

import edu.kit.ifv.domain.shared.datastructure.schedule.action.Activity
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.enums.household.HouseholdType
import edu.kit.ifv.domain.shared.enums.person.Employment
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.synthesis.SynthesisHousehold
import edu.kit.ifv.domain.synthesis.SynthesisPerson
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributesImpl
import edu.kit.ifv.domain.synthesis.attributes.person.HasEmployment
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.isWorker
import edu.kit.ifv.domain.synthesis.behavior.activitygeneration.PreliminaryActivitySchedule
import edu.kit.ifv.units.euros
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

private class EmployedPerson(override val employment: Employment) :
    MinimumPersonAttributes,
    HasEmployment {
    override val age: Int = 30
    override val sex: Sex = Sex.FEMALE
}

private typealias Builder = AssignFixedDestinationBuilder<Unit, MinimumHouseholdAttributes, EmployedPerson>

class AssignFixedDestinationBuilderTest {
    private val school = LocationId.create(ZoneId(1), 3)

    private val household = SynthesisHousehold<MinimumHouseholdAttributes, EmployedPerson>(
        attributes = MinimumHouseholdAttributesImpl(1000.euros, HouseholdType.OTHER_MULTI_PERSON_HH),
    )

    private fun person(employment: Employment, vararg activities: LegacyActivityType) =
        SynthesisPerson(household, 30, Sex.FEMALE, EmployedPerson(employment)).also { person ->
            person.plannedActivities = PreliminaryActivitySchedule(
                activities.mapIndexed { i, type -> Activity.fromTimes(i.hours, (i + 1).hours, type) }.toMutableList(),
            )
            household.members.add(person)
        }

    private val pupil = person(Employment.STUDENT_PRIMARY)
    private val pupilAtSchool = person(Employment.STUDENT_PRIMARY, LegacyActivityType.EDUCATION_PRIMARY)
    private val retireeAtSchool = person(Employment.RETIRED, LegacyActivityType.EDUCATION_PRIMARY)
    private val worker = person(Employment.FULLTIME, LegacyActivityType.WORK)

    private fun Builder.assigned() =
        steps.flatMap { it.generateFixedDestinations(listOf(household)) }.map { it.person }.toSet()

    private val toSchool = SimpleGroupLocator<EmployedPerson> { agents -> agents.map { school } }

    @Test
    fun `steps select persons by employment by default`() {
        val builder = Builder().apply {
            primarySchool {
                activityType = LegacyActivityType.EDUCATION_PRIMARY
                assignmentStrategy = toSchool
            }
        }

        assertEquals(setOf(pupil, pupilAtSchool), builder.assigned())
    }

    @Test
    fun `steps select persons by their planned activities`() {
        val builder = Builder().apply {
            primarySchool(filter = hasPlannedActivity(LegacyActivityType.EDUCATION_PRIMARY)) {
                activityType = LegacyActivityType.EDUCATION_PRIMARY
                assignmentStrategy = toSchool
            }
        }

        assertEquals(setOf(pupilAtSchool, retireeAtSchool), builder.assigned())
    }

    @Test
    fun `filters combine attributes and planned activities`() {
        val builder = Builder().apply {
            work(filter = { it.isWorker() || it.hasPlannedActivity(LegacyActivityType.EDUCATION_PRIMARY) }) {
                activityType = LegacyActivityType.WORK
                assignmentStrategy = toSchool
            }
        }

        assertEquals(setOf(worker, pupilAtSchool, retireeAtSchool), builder.assigned())
    }
}
