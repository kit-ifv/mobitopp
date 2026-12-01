package edu.kit.ifv.application.steps.model

import edu.kit.ifv.application.steps.HasAttractivenessModel
import edu.kit.ifv.application.steps.HasImpedance
import edu.kit.ifv.application.steps.HasLocationRepo
import edu.kit.ifv.application.steps.HasMutableDestinationChoiceModel
import edu.kit.ifv.application.steps.HasMutableModeAvailabilityModel
import edu.kit.ifv.application.steps.HasZoneRepo
import edu.kit.ifv.core.modelsteps.steps.repositoryDependentStep
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationIndex
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.MaximalZone
import edu.kit.ifv.domain.simulation.behavior.destinationchoice.DestinationChoiceCharacteristics
import edu.kit.ifv.domain.simulation.behavior.destinationchoice.legacyDestinationChoice
import edu.kit.ifv.domain.simulation.behavior.destinationchoice.withOpportunityChoice
import edu.kit.ifv.mobitopp.discretechoice.models.FixedChoiceModel
import edu.kit.ifv.mobitopp.discretechoice.models.UtilityBasedChoiceModel

fun <C> C.loadDestinationChoiceModel(
    choiceModel: UtilityBasedChoiceModel<LocationId, DestinationChoiceCharacteristics> =
        this.legacyDestinationChoice,
) where C : HasZoneRepo<*, MaximalZone>, C : HasMutableDestinationChoiceModel,
        C : HasImpedance, C : HasAttractivenessModel, C : HasMutableModeAvailabilityModel =
    repositoryDependentStep(
        "load destination choice model",
        dependentRepositories = setOf(zoneRepository),
    ) {
        destinationChoiceModel =
            choiceModel as? FixedChoiceModel
                ?: choiceModel.fixed(
                    zoneRepository.elements.filter { it.isDestination }.map { it.id }.toSet(),
                )
    }

/**
 * Wraps the current destination choice model, which chooses zones, so that it selects an opportunity of the trip
 * purpose in the chosen zone weighted by attractivity, see
 * [edu.kit.ifv.domain.simulation.behavior.destinationchoice.OpportunityDestinationChoice]. The opportunities are
 * indexed from the location repository when the step is executed, so run it after the locations are loaded and
 * after [loadDestinationChoiceModel]. Add filters to the destination choice model before this step.
 */
fun <C> C.addOpportunityChoice() where C : HasLocationRepo<*, StandardLocation>,
                                       C : HasMutableDestinationChoiceModel =
    repositoryDependentStep(
        "select opportunities in the chosen zones",
        dependentRepositories = setOf(locationRepository),
    ) {
        val opportunities = LocationIndex.of<ActivityType>(locationRepository.elements)
        destinationChoiceModel = destinationChoiceModel.withOpportunityChoice(opportunities)
    }
