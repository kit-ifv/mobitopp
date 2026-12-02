package edu.kit.ifv.domain.shared.location.parser

import edu.kit.ifv.binary.BinaryWritable
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import org.locationtech.jts.geom.Point
import java.io.DataOutputStream

/**
 * Binary form of a location, read by `BinaryLocationReader`.
 *
 * @property purposeCode code of the purpose of an opportunity (see `OpportunityLocation`), [NO_PURPOSE] for other
 * locations.
 * @property attractivity attractivity of an opportunity, 0 for other locations.
 */
data class LocationBinaryRecord(
    val id: LocationId,
    val point: Point,
    val roadAccess: RoadAccess,
    val purposeCode: Int = NO_PURPOSE,
    val attractivity: Double = 0.0,
) : BinaryWritable {

    override fun writeTo(outStream: DataOutputStream) {
        outStream.run {
            writeLong(id.value)
            writeDouble(point.x)
            writeDouble(point.y)
            writeLong(roadAccess.roadId)
            writeDouble(roadAccess.position.toDouble())
            writeInt(purposeCode)
            writeDouble(attractivity)
        }
    }

    companion object {
        /** [purposeCode] of locations that are no opportunity. */
        const val NO_PURPOSE = -1
    }
}
