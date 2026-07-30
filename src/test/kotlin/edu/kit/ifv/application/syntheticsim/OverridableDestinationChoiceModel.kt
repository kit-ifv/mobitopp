package edu.kit.ifv.application.syntheticsim
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.simulation.behavior.destinationchoice.DestinationAlternative
import edu.kit.ifv.domain.simulation.behavior.destinationchoice.DestinationChoiceCharacteristics
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.simulation.behavior.DestinationAlternative
import edu.kit.ifv.domain.simulation.behavior.DestinationChoiceCharacteristics
import edu.kit.ifv.mobitopp.discretechoice.models.ChoiceFilter
import edu.kit.ifv.mobitopp.discretechoice.models.FilteredChoiceModel
import edu.kit.ifv.mobitopp.discretechoice.models.UtilityBasedChoiceModel
import kotlin.random.Random

/**
 * Wraps around a [ChoiceModel] [original] for [DestinationAlternative]. The [overrideDestination] parameter will replace the selection
 * of the original model, if not null. This allows controlling the choice function output.
 */
class OverridableDestinationChoiceModel(
    val original: UtilityBasedChoiceModel<LocationId, DestinationChoiceCharacteristics>,
) : UtilityBasedChoiceModel<LocationId, DestinationChoiceCharacteristics> {
    var overrideDestination: LocationId? = null
    override val name: String = original.name

    context(characteristics: DestinationChoiceCharacteristics, random: Random)
    override fun select(choices: Set<LocationId>): LocationId = overrideDestination ?: original.select(choices)

    context(_: DestinationChoiceCharacteristics)
    override fun utility(alternative: LocationId): Double = throw UnsupportedOperationException("Not yet implemented")

    override fun probabilities(utilities: Map<LocationId, Double>): Map<LocationId, Double> =
        throw UnsupportedOperationException(
            "Not yet implemented",
        )

    context(_: DestinationChoiceCharacteristics, random: Random)
    override fun selectInjected(
        choices: Set<LocationId>,
        injections: Map<LocationId, (Double) -> Double>,
    ): LocationId = throw UnsupportedOperationException("Not yet implemented")
}
