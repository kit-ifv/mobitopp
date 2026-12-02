package edu.kit.ifv.domain.synthesis.behavior.fixeddestinations
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.synthesis.SynthesisHousehold
import edu.kit.ifv.domain.synthesis.SynthesisPerson
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.HasEmployment
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.isPrimaryStudent
import edu.kit.ifv.domain.synthesis.attributes.person.isSecondaryStudent
import edu.kit.ifv.domain.synthesis.attributes.person.isTertiaryStudent
import edu.kit.ifv.domain.synthesis.attributes.person.isWorker
import edu.kit.ifv.domain.synthesis.results.FixedDestinationElements

/**
 * Decides whether a person gets a fixed destination in a [AssignFixedDestinationBuilder.FixedLocationAssignmentStep].
 * Filters on the person attributes (e.g. `{ it.isWorker() }`, [MinimalistPerson][edu.kit.ifv.domain.synthesis.behavior.MinimalistPerson]
 * extensions can be passed as references) or on the generated activities, see [hasPlannedActivity].
 */
typealias FixedDestinationFilter<S, T> = (SynthesisPerson<S, T>) -> Boolean

/**
 * Whether the person has at least one planned activity of [activityType]. The activities have to be generated (and,
 * if the type is a detailed one, refined) before the fixed destinations are assigned.
 */
fun SynthesisPerson<*, *>.hasPlannedActivity(activityType: ActivityType): Boolean =
    plannedActivities.any { it.type == activityType }

/**
 * A [FixedDestinationFilter] that selects the persons with at least one planned activity of [activityType], e.g.
 * `primarySchool(filter = hasPlannedActivity(EDUCATION_PRIMARY)) { ... }`. Combine it with attribute filters in a
 * lambda, e.g. `{ it.isWorker() || it.hasPlannedActivity(WORK) }`.
 */
fun <S : MinimumHouseholdAttributes, T : MinimumPersonAttributes> hasPlannedActivity(
    activityType: ActivityType,
): FixedDestinationFilter<S, T> = { it.hasPlannedActivity(activityType) }

/**
 * This class provides the syntax to build the fixed destinations of agents.
 */
class AssignFixedDestinationBuilder<AREA, S : MinimumHouseholdAttributes, T : MinimumPersonAttributes> {

    /**
     * Represents a step in the assignment process, where individuals (agents) are matched with destinations
     * based on a given filter and assignment logic. This class is responsible for generating the list of fixed
     * destination elements for a given target group.
     *
     * @param activityType The type of activity for which the agents are assigned a location.
     * @param filter A predicate function that filters the target agents based on some condition.
     * @param assignFunction A function that maps the filtered agents to their respective destinations.
     */
    inner class FixedLocationAssignmentStep(
        private val activityType: ActivityType,
        private val filter: FixedDestinationFilter<S, T>,
        private val assignFunction: SimpleGroupLocator<in T>,
    ) {

        fun generateFixedDestinations(target: Collection<SynthesisHousehold<S, T>>): List<FixedDestinationElements> {
            val applicableAgents = target.flatMap { it.members }.filter(filter)
            return applicableAgents.zip(assignFunction.match(applicableAgents)) { person, location ->
                FixedDestinationElements(person, activityType, location)
            }
        }
    }

    val steps: MutableList<FixedLocationAssignmentStep> = mutableListOf()
    fun forActivity(lambda: AssignFixedDestinationBuilder<AREA, S, T>.FixedLocationConfig.() -> Unit) {
        val element = FixedLocationConfig()
        element.apply(lambda)
        steps.add(FixedLocationAssignmentStep(element.activityType, element.filter, element.assignmentStrategy))
    }

    /** Adds a step for the persons matching [filter], configured by [lambda] (its `filter` is not used). */
    fun forActivity(
        filter: FixedDestinationFilter<S, T>,
        lambda: AssignFixedDestinationBuilder<AREA, S, T>.FixedLocationConfig.() -> Unit,
    ) {
        val element = FixedLocationConfig()
        element.apply(lambda)
        steps.add(FixedLocationAssignmentStep(element.activityType, filter, element.assignmentStrategy))
    }

    /**
     * A config object that allows the assignment of the attributes of [FixedLocationAssignmentStep]. This class exists
     * so that other configurations (either by .apply{} or some builder call lambda() with a receiver object) can be
     * configured with little code effort and just being able to write activity = Act.X filter = {::isWorker} or similar
     */
    inner class FixedLocationConfig {
        lateinit var activityType: ActivityType
        lateinit var assignmentStrategy: SimpleGroupLocator<in T>
        lateinit var filter: FixedDestinationFilter<S, T>
    }
}

/*
 * Steps of frequently assigned fixed destinations. By default, they select the persons by their employment (which
 * requires the employment as person attribute). Pass a different [FixedDestinationFilter] as `filter` to select them
 * otherwise, e.g. by their generated activities with [hasPlannedActivity].
 */

/** Fixed destinations of primary education, by default for primary students. */
fun <AREA, S : MinimumHouseholdAttributes, T> AssignFixedDestinationBuilder<AREA, S, T>.primarySchool(
    filter: FixedDestinationFilter<S, T> = { it.isPrimaryStudent() },
    lambda: AssignFixedDestinationBuilder<AREA, S, T>.FixedLocationConfig.() -> Unit,
) where T : HasEmployment, T : MinimumPersonAttributes = forActivity(filter, lambda)

/** Fixed destinations of secondary education, by default for secondary students. */
fun <AREA, S : MinimumHouseholdAttributes, T> AssignFixedDestinationBuilder<AREA, S, T>.secondarySchool(
    filter: FixedDestinationFilter<S, T> = { it.isSecondaryStudent() },
    lambda: AssignFixedDestinationBuilder<AREA, S, T>.FixedLocationConfig.() -> Unit,
) where T : HasEmployment, T : MinimumPersonAttributes = forActivity(filter, lambda)

/** Fixed destinations of tertiary education, by default for tertiary students. */
fun <AREA, S : MinimumHouseholdAttributes, T> AssignFixedDestinationBuilder<AREA, S, T>.tertiarySchool(
    filter: FixedDestinationFilter<S, T> = { it.isTertiaryStudent() },
    lambda: AssignFixedDestinationBuilder<AREA, S, T>.FixedLocationConfig.() -> Unit,
) where T : HasEmployment, T : MinimumPersonAttributes = forActivity(filter, lambda)

/** Fixed destinations of work, by default for full-time and part-time employed persons. */
fun <AREA, S : MinimumHouseholdAttributes, T> AssignFixedDestinationBuilder<AREA, S, T>.work(
    filter: FixedDestinationFilter<S, T> = { it.isWorker() },
    lambda: AssignFixedDestinationBuilder<AREA, S, T>.FixedLocationConfig.() -> Unit,
) where T : HasEmployment, T : MinimumPersonAttributes = forActivity(filter, lambda)
