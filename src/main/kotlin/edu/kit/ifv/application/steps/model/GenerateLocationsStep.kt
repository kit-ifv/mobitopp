package edu.kit.ifv.application.steps.model

import edu.kit.ifv.core.modelsteps.Context
import edu.kit.ifv.core.modelsteps.steps.modelStep
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.LocationService

/**
 * Generates the opportunity locations of all purposes configured in [locations] (all except home) and adds them to
 * the location repository of the service. New location ids are allowed during this step.
 *
 * Home locations are generated per household, e.g. with `assignHouseholdLocationsInBulk` and
 * `PurposeLocations(locations, HOME)`.
 */
fun <C : Context> C.generateOpportunities(locations: LocationService<*, *>) = modelStep(
    name = "Generate opportunity locations for ${locations.purposes}",
) {
    LocationId.withNewLocations { locations.generateOpportunities() }
}
