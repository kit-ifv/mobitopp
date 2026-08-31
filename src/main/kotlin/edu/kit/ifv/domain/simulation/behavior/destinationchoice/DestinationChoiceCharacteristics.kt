package edu.kit.ifv.domain.simulation.behavior.destinationchoice

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.simulation.agent.PersonAgent
import edu.kit.ifv.utils.units.AbsoluteTime
import kotlin.random.Random

interface DestinationChoiceCharacteristics {
    val person: PersonAgent
    val time: AbsoluteTime
    val origin: LocationId

    companion object {
        @Suppress("LongParameterList")
        operator fun invoke(
            person: PersonAgent,
            time: AbsoluteTime,
            origin: LocationId,
        ): DestinationChoiceCharacteristics = DestinationChoiceCharacteristicsImpl(
            person,
            time,
            origin,
        )
    }
}

fun DestinationChoiceCharacteristics.with(choice: LocationId) = DestinationAlternative(this, choice)

data class DestinationChoiceCharacteristicsImpl(
    override val person: PersonAgent,
    override val time: AbsoluteTime,
    override val origin: LocationId,
) : DestinationChoiceCharacteristics {

    val random: Random
        get() = person.random
}

data class DestinationAlternative(val original: DestinationChoiceCharacteristics, val choice: LocationId) :
    DestinationChoiceCharacteristics by original
