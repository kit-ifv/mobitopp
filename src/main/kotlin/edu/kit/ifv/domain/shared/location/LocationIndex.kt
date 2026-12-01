package edu.kit.ifv.domain.shared.location

import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType

/**
 * The centroid of the zone as location, with the id of the zone (local id 0, see [LocationId.containsOnlyZone]).
 * Zone-level destinations, e.g. of the destination choice, are these locations.
 */
fun Zone<HasRegionType>.centroidAsLocation(): StandardLocation =
    StandardLocation(LocationId.create(zoneId), centroidLocation, this, RoadAccess.INVALID)

/** Whether this is the location of a zone itself, see [centroidAsLocation]. */
val StandardLocation.isZoneCentroid: Boolean get() = id.containsOnlyZone()

/**
 * Read-only lookup of locations, e.g. of a location repository, grouped by zone and, for opportunities, by purpose
 * of type [P]. Locations without purpose (homes, zone centroids, opportunities whose purpose is no [P]) are only
 * grouped by zone. It is a snapshot: create it again with [of] after the locations changed. The order of the
 * locations is kept.
 */
class LocationIndex<P> @PublishedApi internal constructor(
    locations: Sequence<StandardLocation>,
    isPurpose: (Any?) -> Boolean,
) {
    private class ZoneLocations<P>(
        val all: List<StandardLocation>,
        val centroid: StandardLocation?,
        val byPurpose: Map<P, List<OpportunityLocation<P>>>,
    )

    private val byZone: Map<ZoneId, ZoneLocations<P>> = locations.groupBy { it.zoneId }.mapValues { (_, inZone) ->
        @Suppress("UNCHECKED_CAST") // checked by isPurpose
        val opportunities = inZone.filter { (it as? OpportunityLocation<*>)?.purpose?.let(isPurpose) == true }
            as List<OpportunityLocation<P>>
        ZoneLocations(inZone, inZone.firstOrNull { it.isZoneCentroid }, opportunities.groupBy { it.purpose })
    }

    private val zonesByPurpose: Map<P, Set<ZoneId>> = byZone
        .flatMap { (zone, locations) -> locations.byPurpose.keys.map { it to zone } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, zones) -> zones.toSet() }

    /** The zones with at least one location. */
    val zones: Set<ZoneId> get() = byZone.keys

    /** The purposes with at least one opportunity. */
    val purposes: Set<P> get() = zonesByPurpose.keys

    /** All locations of [zone]. */
    fun inZone(zone: ZoneId): List<StandardLocation> = byZone[zone]?.all.orEmpty()

    /** The location of [zone] itself, see [centroidAsLocation]; null if the locations contain none. */
    fun centroid(zone: ZoneId): StandardLocation? = byZone[zone]?.centroid

    /** The opportunities of [purpose] in [zone]. */
    fun opportunities(purpose: P, zone: ZoneId): List<OpportunityLocation<P>> =
        byZone[zone]?.byPurpose?.get(purpose).orEmpty()

    /** All opportunities of [purpose]. */
    fun opportunities(purpose: P): List<OpportunityLocation<P>> =
        zonesWith(purpose).flatMap { opportunities(purpose, it) }

    /** The zones with at least one opportunity of [purpose]. */
    fun zonesWith(purpose: P): Set<ZoneId> = zonesByPurpose[purpose].orEmpty()

    /**
     * The centroids of the zones with at least one opportunity of [purpose], e.g. the candidates of a selection that
     * chooses a zone first.
     *
     * @throws IllegalArgumentException if such a zone has no centroid location.
     */
    fun centroidsOfZonesWith(purpose: P): List<StandardLocation> = zonesWith(purpose).map { zone ->
        requireNotNull(centroid(zone)) { "Zone ${zone.value} has opportunities of $purpose but no centroid location" }
    }

    companion object {
        /** Indexes [locations]; opportunities whose purpose is a [P] are grouped by purpose. */
        inline fun <reified P> of(locations: Sequence<StandardLocation>): LocationIndex<P> =
            LocationIndex(locations) { it is P }

        /** Indexes [locations]; opportunities whose purpose is a [P] are grouped by purpose. */
        inline fun <reified P> of(locations: Iterable<StandardLocation>): LocationIndex<P> = of(locations.asSequence())
    }
}
