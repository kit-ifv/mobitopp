package edu.kit.ifv.domain.synthesis.behavior.locationgeneration

import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.AssignHouseholdLocations
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.GroupAssignHouseholdLocations
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Generates locations for purposes without the caller knowing which location models are used, e.g. configured from a
 * location generation YAML file.
 *
 * - [newLocations] creates new locations for a purpose in a zone, e.g. home locations for generated households.
 *   The caller stores them.
 * - [generateOpportunities] creates the locations of all opportunity purposes (all purposes except home) in advance
 *   and stores them in the location repository of the service.
 */
interface LocationService<ZONE, P> {
    /** The purposes this service can generate locations for. */
    val purposes: Set<P>

    /** [count] new locations for [purpose] in [zone]; they are not stored. */
    fun newLocations(purpose: P, zone: ZONE, count: Int): List<StandardLocation>

    /** A new location for [purpose] in [zone]; it is not stored. */
    fun newLocation(purpose: P, zone: ZONE): StandardLocation = newLocations(purpose, zone, 1).single()

    /**
     * Generates the opportunity locations of all zones and adds them to the location repository. New location ids
     * must be allowed, see `LocationId.withNewLocations`.
     */
    fun generateOpportunities(): List<OpportunityLocation<P>>
}

/**
 * A [LocationService] using one [LocationGenerator] per purpose.
 *
 * Random numbers: each zone has one generator from [zoneRandom],
 * which must return the same generator for a zone on every call: e.g. `SeededProvider.provideFor(zone)`.
 * On the first request of a purpose in a zone, one number of the zone generator seeds a generator
 * for that zone and purpose, which is used for all its later requests.
 * In this way, repeated requests of one purpose do not change the random numbers of other purposes.
 *
 * @param generators location generator per purpose, including home.
 * @param opportunities number of locations per zone of each opportunity purpose and their attractivities, see
 * [NumberOfLocationsModel.locationAttractivities]; home is not part of it.
 * @param repository location repository the generated opportunities are added to.
 * @param homePurpose purpose of home locations, if any; it must not be an opportunity, as home locations are generated
 * per household with [newLocations].
 */
class DefaultLocationService<ZONE, P>(
    private val zones: Collection<ZONE>,
    private val generators: Map<P, LocationGenerator<ZONE, P>>,
    private val opportunities: Map<P, NumberOfLocationsModel<ZONE, P>>,
    private val repository: MutableRepository<StandardLocation, LocationId>,
    private val zoneRandom: (ZONE) -> Random,
    homePurpose: P? = null,
) : LocationService<ZONE, P> {

    init {
        val missing = opportunities.keys - generators.keys
        require(missing.isEmpty()) { "No location generator for the opportunity purposes $missing" }
        require(homePurpose == null || homePurpose !in opportunities) {
            "The home purpose $homePurpose must not be an opportunity purpose"
        }
    }

    private val purposeRandoms = ConcurrentHashMap<Pair<ZONE, P>, Random>()

    override val purposes: Set<P> get() = generators.keys

    override fun newLocations(purpose: P, zone: ZONE, count: Int): List<StandardLocation> {
        val generator = requireNotNull(generators[purpose]) { "No location generation configured for purpose $purpose" }
        return generator.generate(zone, purpose, count, randomFor(zone, purpose))
    }

    override fun generateOpportunities(): List<OpportunityLocation<P>> =
        opportunities.flatMap { (purpose, numberOfLocations) ->
            zones.flatMap { zone ->

                // one attractivity (size) per location
                val attractivities = numberOfLocations.locationAttractivities(zone, purpose)
                val locations = newLocations(purpose, zone, attractivities.size)
                check(locations.size == attractivities.size) {
                    "The location generator of $purpose created ${locations.size} instead of ${attractivities.size}" +
                        " locations in zone $zone"
                }
                locations.zip(attractivities) { location, attractivity ->
                    OpportunityLocation(location, purpose, attractivity)
                }
            }.also { repository.addElements("Generated opportunities for $purpose", it) }
        }

    private fun randomFor(zone: ZONE, purpose: P): Random = purposeRandoms.computeIfAbsent(zone to purpose) {
        val zoneGenerator = zoneRandom(zone)
        Random(synchronized(zoneGenerator) { zoneGenerator.nextLong() })
    }
}

/**
 * A [LocationService] bound to one purpose, usable wherever the existing household location interfaces are expected,
 * e.g. `assignHouseholdLocationsInBulk` or `SynthesisSteps.assignLocations`. The group variant generates all
 * locations of a zone in one call.
 */
class PurposeLocations<Z : HasRegionType, P, H>(
    private val locations: LocationService<Zone<Z>, P>,
    val homePurpose: P,
) : AssignHouseholdLocations<Zone<Z>, H>,
    GroupAssignHouseholdLocations<Zone<Z>, H> {

    override fun generateLocation(zone: Zone<Z>, household: H): StandardLocation =
        locations.newLocation(homePurpose, zone)

    override fun generateLocations(zone: Zone<Z>, householdsToLocate: List<H>): List<Pair<H, StandardLocation>> =
        householdsToLocate.zip(locations.newLocations(homePurpose, zone, householdsToLocate.size))
}
