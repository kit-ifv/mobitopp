package edu.kit.ifv.application.steps.model
import edu.kit.ifv.application.steps.HasLocationRepo
import edu.kit.ifv.application.steps.HasZoneRepo
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.core.modelsteps.scopes.updateBulkStep
import edu.kit.ifv.core.modelsteps.scopes.updateEachStep
import edu.kit.ifv.domain.shared.data.household.HouseholdId
import edu.kit.ifv.domain.shared.location.Location
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasCentroid
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.household.Household
import edu.kit.ifv.domain.simulation.data.household.MutableHousehold
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.AssignAroundPoint
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.AssignHouseholdLocations
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.GroupAssignHouseholdLocations
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.TrivialGroupStrategy
import edu.kit.ifv.units.meters

// TODO generalize MutableHousehold to HasMutableStandardLocation etc.
// TODO add model step to select location in polygon

/**
 * Assigns home locations to each household individually.
 *
 * This step iterates over each household in the [repository] and uses the provided [model]
 * to generate and assign a specific location (e.g., coordinates) within its assigned zone. Households that already
 * have a specific location (not only a zone) keep it.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasZoneRepo] for [Zone] and [HasLocationRepo] for [Location].
 * @param repository The mutable repository of households to update. Provided via context.
 * @param model The model used to generate locations. Defaults to [AssignAroundPoint]. New location ids are allowed
 * while it generates them.
 */
context(repository: MutableRepository<MutableHousehold, HouseholdId>)
fun <C, Z> C.assignHouseholdLocation(
    model: AssignHouseholdLocations<Zone<Z>, Household> = AssignAroundPoint(
        100.meters,
    ),
) where C : HasZoneRepo<*, Zone<Z>>, Z : HasRegionType, Z : HasCentroid,
        C : HasLocationRepo<StandardLocation, StandardLocation> =
    updateEachStep(
        name = "Assign Home Location to each Household",
        dependentRepositories = setOf(zoneRepository),
    ) { household ->
        // keep specific locations, e.g. of the synthesis or of legacy files
        if (!household.location.containsOnlyZone()) return@updateEachStep
        val zone = getZone(household.location)
        val houseLocation = LocationId.withNewLocations { model.generateLocation(zone, household) }
        mutableLocationRepository.addElements("", listOf(houseLocation))
        household.location = houseLocation.id
    }

/**
 * Assigns home locations to households in bulk, grouped by zone.
 *
 * This step groups households by their zone and then uses the provided [model] to generate
 * and assign locations for all households in each zone at once. This can be more efficient
 * for certain location assignment strategies. Households that already have a specific location keep it.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasZoneRepo] for [Zone].
 * @param repository The mutable repository of households to update. Provided via context.
 * @param model The model used to generate locations in bulk. Defaults to [TrivialGroupStrategy]. New location ids
 * are allowed while it generates them.
 */
context(
    houseRepo: MutableRepository<MutableHousehold, HouseholdId>,
    locationRepo: MutableRepository<StandardLocation, LocationId>
)
fun <C, Z> C.assignHouseholdLocationsInBulk(
    model: GroupAssignHouseholdLocations<Zone<Z>, MutableHousehold> =
        TrivialGroupStrategy(AssignAroundPoint(100.meters)),
) where C : HasZoneRepo<*, Zone<Z>>, Z : HasRegionType, Z : HasCentroid = context(houseRepo) {
    updateBulkStep(
        name = "Assign Home Location to Households grouped by zone",
        dependentRepositories = setOf(zoneRepository),
    ) { households ->
        // keep specific locations, e.g. of the synthesis or of legacy files
        val householdsByZone = households.filter { it.location.containsOnlyZone() }.groupBy { it.location }
        householdsByZone.entries.forEach { (id, households) ->
            val zone = getZone(id)

            LocationId.withNewLocations { model.generateLocations(zone, households) }.also { pairs ->
                locationRepo.addElements("Add housholds", pairs.toMap().values)
            }.forEach { (hh, loc) ->
                hh.location = loc.id
            }
        }
    }
}
