package edu.kit.ifv.domain.simulation.parser.binary

import edu.kit.ifv.binary.ElementWiseBinaryReader
import edu.kit.ifv.domain.shared.data.person.PersonId
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.simulation.data.ActivityLocation
import edu.kit.ifv.utils.CodePlan
import java.nio.ByteBuffer

@Suppress("MagicNumber")
class FixedDestinationReader(
//    val personConverter: (PersonId) -> Person?,
    private val activityTypeConverter: CodePlan<ActivityType>,
) : ElementWiseBinaryReader<ActivityLocation> {

    override fun ByteBuffer.decode(stringLength: Int): ActivityLocation? {
        val personId = PersonId(long)
        val activityType = activityTypeConverter.decode(int)
        val locationId = LocationId(long)
        return ActivityLocation(personId, activityType, locationId)
    }
}
