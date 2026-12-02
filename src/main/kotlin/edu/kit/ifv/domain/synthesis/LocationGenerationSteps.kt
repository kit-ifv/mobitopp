package edu.kit.ifv.domain.synthesis

import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationIndex
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.LocationService
import edu.kit.ifv.utils.random.Histogram

/**
 * Generates the opportunities of all purposes of [locations] except home, e.g. workplaces, and adds them to the
 * [SynthesisSteps.locationRepository] (the repository the service was created with). New location ids are allowed
 * during this step.
 *
 * @return an index of the location repository, which holds the opportunities and the zone centroids.
 */
inline fun <AREA, S, T, reified P> SynthesisSteps<AREA, S, T>.generateOpportunities(
    locations: LocationService<*, P>,
): LocationIndex<P> where S : MinimumHouseholdAttributes, T : MinimumPersonAttributes {
    LocationId.withNewLocations { locations.generateOpportunities() }
    return LocationIndex.of(locationRepository.elements)
}

/**
 * Generates one location per household for [purpose] (e.g. HOME), grouped by zone, assigns it to the household and
 * adds it to the [SynthesisSteps.locationRepository]. New location ids are allowed during this step.
 *
 * @param locations e.g. a service created from a location generation config.
 */
fun <Z, S, T, P> SynthesisSteps<Zone<Z>, S, T>.assignHouseholdLocations(
    purpose: P,
    locations: LocationService<Zone<Z>, P>,
) where Z : HasRegionType, S : MinimumHouseholdAttributes, T : MinimumPersonAttributes {
    val generated = LocationId.withNewLocations {
        householdsByZone.flatMap { (zone, households) ->
            households.zip(locations.newLocations(purpose, zone, households.size)) { household, location ->
                household.attributes.location = location.id
                location
            }
        }
    }
    locationRepository.addElements("Generated household locations for $purpose", generated)
}

/**
 * Replaces each fixed destination that is a zone (its centroid, see [LocationIndex.centroidsOfZonesWith]) by an
 * opportunity of its purpose in that zone, drawn weighted by [OpportunityLocation.attractivity] with the random
 * generator of the person. Fixed destinations that already are specific locations are kept. Run it after
 * `assignFixedDestinations`.
 *
 * @param opportunities e.g. the index returned by [generateOpportunities].
 * @throws IllegalArgumentException if a chosen zone has no opportunity of the purpose; select the fixed destinations
 * from [LocationIndex.centroidsOfZonesWith] to avoid this.
 */
fun <AREA, S, T> SynthesisSteps<AREA, S, T>.assignOpportunities(
    opportunities: LocationIndex<ActivityType>,
)
    where S : MinimumHouseholdAttributes, T : MinimumPersonAttributes {
    val histograms = mutableMapOf<Pair<ActivityType, ZoneId>, Histogram<OpportunityLocation<ActivityType>>>()
    fun histogram(purpose: ActivityType, zone: ZoneId) = histograms.getOrPut(purpose to zone) {
        val candidates = opportunities.opportunities(purpose, zone)
        require(candidates.isNotEmpty()) {
            "Fixed destination $purpose in zone ${zone.value}, but the zone has no opportunity of $purpose. " +
                "Select the fixed destinations from the zones with opportunities (centroidsOfZonesWith)."
        }
        Histogram("opportunities of $purpose in zone ${zone.value}", candidates.associateWith { it.attractivity })
    }

    households.flatMap { it.members }.forEach { person ->
        val random = randomProvider.provideFor(person)
        person.fixedDestinations.replaceAll { purpose, location ->
            if (location.containsOnlyZone()) histogram(purpose, location.zoneId).drawValue(random).id else location
        }
    }
    fixedDestinations = fixedDestinations.map {
        it.copy(location = it.person.fixedDestinations.getValue(it.activityType))
    }
}
