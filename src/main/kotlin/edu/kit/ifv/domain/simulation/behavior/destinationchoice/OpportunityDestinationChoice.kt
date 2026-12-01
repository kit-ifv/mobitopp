package edu.kit.ifv.domain.simulation.behavior.destinationchoice

import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationIndex
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.mobitopp.discretechoice.models.FixedChoiceModel
import edu.kit.ifv.utils.random.Histogram
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Destination choice in two stages: [zoneChoice] selects a zone (its centroid location, see
 * `centroidAsLocation`), then an opportunity of the purpose in that zone is drawn weighted by
 * [OpportunityLocation.attractivity], with the same random generator.
 *
 * The zone location is kept if the zone has no opportunity of the purpose, and a selection that already is a
 * specific location is returned unchanged. Utilities and probabilities are those of [zoneChoice].
 *
 * Add filters to [zoneChoice] before wrapping it: `addFilter` is delegated and returns a model without the
 * opportunity choice.
 *
 * @param purposeOf the purpose of the trip, by default the purpose used by the legacy destination choice.
 */
class OpportunityDestinationChoice(
    val zoneChoice: FixedChoiceModel<LocationId, DestinationChoiceCharacteristics>,
    private val opportunities: LocationIndex<ActivityType>,
    private val purposeOf: (DestinationChoiceCharacteristics) -> ActivityType = { context(it) { purpose } },
) : FixedChoiceModel<LocationId, DestinationChoiceCharacteristics> by zoneChoice {

    // built lazily, the simulation may choose destinations in parallel
    private val histograms = ConcurrentHashMap<Pair<ActivityType, ZoneId>, Histogram<LocationId>>()

    override val name: String = "${zoneChoice.name} with opportunity choice"

    context(characteristics: DestinationChoiceCharacteristics, random: Random)
    override fun select(): LocationId = opportunityIn(zoneChoice.select())

    context(characteristics: DestinationChoiceCharacteristics, random: Random)
    override fun select(choices: Set<LocationId>): LocationId = opportunityIn(zoneChoice.select(choices))

    context(characteristics: DestinationChoiceCharacteristics, random: Random)
    override fun selectInjected(choices: Set<LocationId>, injections: Map<LocationId, (Double) -> Double>) =
        opportunityIn(zoneChoice.selectInjected(choices, injections))

    context(characteristics: DestinationChoiceCharacteristics, random: Random)
    private fun opportunityIn(selected: LocationId): LocationId {
        if (!selected.containsOnlyZone()) return selected
        return histogram(purposeOf(characteristics), selected.zoneId)?.drawValue(random) ?: selected
    }

    private fun histogram(purpose: ActivityType, zone: ZoneId): Histogram<LocationId>? {
        val key = purpose to zone
        histograms[key]?.let { return it }
        val candidates = opportunities.opportunities(purpose, zone)
        if (candidates.isEmpty()) return null
        return histograms.computeIfAbsent(key) {
            Histogram(
                "opportunities of $purpose in zone ${zone.value}",
                candidates.associate { it.id to it.attractivity },
            )
        }
    }
}

/**
 * Selects an opportunity in the zone this destination choice selects, weighted by attractivity, see
 * [OpportunityDestinationChoice]. E.g. `destinationChoiceModel = legacyDestinationChoice.withOpportunityChoice(index)`.
 */
fun FixedChoiceModel<LocationId, DestinationChoiceCharacteristics>.withOpportunityChoice(
    opportunities: LocationIndex<ActivityType>,
    purposeOf: (DestinationChoiceCharacteristics) -> ActivityType = { context(it) { purpose } },
): FixedChoiceModel<LocationId, DestinationChoiceCharacteristics> =
    OpportunityDestinationChoice(this, opportunities, purposeOf)
