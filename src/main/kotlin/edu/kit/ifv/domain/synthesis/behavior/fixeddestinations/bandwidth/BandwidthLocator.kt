package edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.bandwidth
import edu.kit.ifv.domain.shared.behavior.AttractivenessModel
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.DistanceMetric
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.jts.LocationKDTree
import edu.kit.ifv.domain.synthesis.attributes.person.HasCommuteDistance
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.SurveyPerson
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.SimpleLocator
import edu.kit.ifv.mobitopp.discretechoice.models.DiscreteChoiceModel
import edu.kit.ifv.units.Distance
import edu.kit.ifv.utils.WithMetric
import kotlin.random.Random

/**
 * The bandwidth locator first determines which potential locations are valid targets by filtering the locations which
 * are within the commute distance of the agent +/- the poleRadius defined in the [BandwidthParameters]. If no locations
 * are within the band around the home location of the agent, all locations are considered valid.
 *
 * As second step a discrete choice model is used to determine the utility of each location individually. The input
 * for the discrete choice model can be found in [LocationAlternative]
 */
class BandwidthLocator<T>(
    private val distanceMetric: DistanceMetric, // TODO: DistanceMetric anstatt distance für Luftlinie
    private val locationResolver: (LocationId) -> StandardLocation,
    private val potentialLocations: List<StandardLocation>,
    val attractivenessModel: AttractivenessModel,
    val activityType: ActivityType,
    var parameters: BandwidthParameters = BandwidthParameters(),
    var model: DiscreteChoiceModel<WithMetric<StandardLocation, Distance>, LocationAlternative, BandwidthParameters> =
        standardBandwidthChoiceModel.build(
            parameters,
        ),
    @Suppress("MagicNumber")
    private val randomSource: () -> Random = { Random(42) },
) : SimpleLocator<T> where T : HasCommuteDistance, T : MinimumPersonAttributes {

    private val locationTree
        get() = LocationKDTree(potentialLocations)

    private val random = randomSource()

    override fun locate(agent: SurveyPerson<T>): LocationId {
        var validTargets =
            validTargetsForAgent(agent)
        if (validTargets.isEmpty()) {
            validTargets = potentialLocations.sortedBy { distanceMetric.evaluate(it.id, agent.homeLocation) }
                .map { WithMetric(it, distanceMetric.evaluate(it, agent.homeLocation)) }.toSet()
        }

        return context(LocationAlternative(attractivenessModel, activityType), random) {
            model.select(validTargets).item.id
        }
    }

    /**
     * Determine which locations are within the band radius of an agents home location, using the [parameters] pole
     * radius.
     */

    fun validTargetsForAgent(agent: SurveyPerson<T>): Set<WithMetric<StandardLocation, Distance>> {
        val poleRadius = parameters.poleRadius
        val homeLocation = agent.homeLocation
        return locationTree.sequenceFor(locationResolver(homeLocation))
            .dropWhile { distanceMetric.evaluate(it.item, homeLocation) <= agent.attributes.distanceWork - poleRadius }
            .takeWhile { distanceMetric.evaluate(it.item, homeLocation) <= agent.attributes.distanceWork + poleRadius }
            .toSet()
    }
}
