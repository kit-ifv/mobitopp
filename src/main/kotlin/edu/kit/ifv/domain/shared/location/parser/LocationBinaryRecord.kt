package edu.kit.ifv.domain.shared.location.parser

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.utils.binary.BinaryWritable
import org.locationtech.jts.geom.Point
import java.io.DataOutputStream

data class LocationBinaryRecord(
    val id: LocationId,
    val point: Point,
    val roadAccess: RoadAccess
) : BinaryWritable {

    override fun writeTo(outStream: DataOutputStream) {
        outStream.run {
            writeLong(id.value)
            writeDouble(point.x)
            writeDouble(point.y)
            writeLong(roadAccess.roadId)
            writeDouble(roadAccess.position.toDouble())
        }
    }
}