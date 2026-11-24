package edu.kit.ifv.domain.simulation.parser.binary

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.units.share
import edu.kit.ifv.binary.ElementWiseBinaryReader
import java.nio.ByteBuffer

class BinaryLocationReader(
    private val zoneConverter: (ZoneId) -> Zone<HasRegionType>,
) : ElementWiseBinaryReader<StandardLocation> {

    override fun ByteBuffer.decode(stringLength: Int): StandardLocation {
        val locationId = LocationId(long)
        LocationId.advancePast(locationId)
        val coordinate = PointCreator.createWGS(
            double,
            double,
        )
        val roadAccess = RoadAccess(long, double.share())
        return StandardLocation(
            locationId = locationId,
            position = coordinate,
            zone = zoneConverter(locationId.zoneId),
            roadAccess = roadAccess,
        )
    }
}