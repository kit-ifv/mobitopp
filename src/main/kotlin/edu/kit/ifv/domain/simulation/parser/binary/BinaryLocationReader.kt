package edu.kit.ifv.domain.simulation.parser.binary

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.household.MutableHousehold
import edu.kit.ifv.units.share
import edu.kit.ifv.utils.binary.BinaryReader
import java.nio.ByteBuffer

class BinaryLocationReader(
    private val zoneConverter: (ZoneId) -> Zone<HasRegionType>,
) : BinaryReader<StandardLocation> {

    override fun ByteBuffer.decode(stringLength: Int): StandardLocation {
        val locationId = LocationId(long)
        val coordinate = PointCreator.createWGS(
            double,
            double,
        )
        val roadAccess = RoadAccess(long, double.share())
        return StandardLocation(
            position = coordinate,
            zone = zoneConverter(locationId.zoneId),
            roadAccess = roadAccess,
        )
    }
}