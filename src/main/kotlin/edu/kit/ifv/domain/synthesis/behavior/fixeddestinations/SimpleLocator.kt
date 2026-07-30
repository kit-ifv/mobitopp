package edu.kit.ifv.domain.synthesis.behavior.fixeddestinations
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.SurveyPerson
import edu.kit.ifv.utils.collections.addProgressBar

/**
 * The locations in this class are already set, thus only a locate needs to be implemented. This is useful if you don't
 * want to microscopically manage the potential locations of each agent.
 */
fun interface SimpleLocator<T : MinimumPersonAttributes> :
    AdjustableAgentLocator<T>,
    SimpleGroupLocator<T> {
    fun locate(agent: SurveyPerson<T>): LocationId

    override fun locate(agent: SurveyPerson<T>, locations: Collection<LocationId>) = locate(agent)

    override fun match(agents: Collection<SurveyPerson<T>>): List<LocationId> =
        agents.addProgressBar("Running Fixed Destination Locator").map {
            locate(it)
        }

    override fun match(
        agents: Collection<SurveyPerson<T>>,
        potentialLocations: Collection<LocationId>,
    ): List<LocationId> = agents.map { locate(it) }
}
