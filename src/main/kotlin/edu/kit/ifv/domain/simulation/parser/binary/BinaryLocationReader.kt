package edu.kit.ifv.domain.simulation.parser.binary

import edu.kit.ifv.binary.ElementWiseBinaryReader
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.parser.LocationBinaryRecord
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.units.share
import edu.kit.ifv.utils.CodePlan
import java.nio.ByteBuffer

/**
 * Reads locations written as [LocationBinaryRecord]; locations with a purpose are read as [OpportunityLocation].
 *
 * @param purposes decodes the purpose codes of opportunities; required if the file contains opportunities.
 */
class BinaryLocationReader(
    private val zoneConverter: (ZoneId) -> Zone<HasRegionType>,
    private val purposes: CodePlan<ActivityType>? = null,
) : ElementWiseBinaryReader<StandardLocation> {

    override fun ByteBuffer.decode(stringLength: Int): StandardLocation {
        val locationId = LocationId(long)
        LocationId.advancePast(locationId)
        val coordinate = PointCreator.createWGS(
            double,
            double,
        )
        val roadAccess = RoadAccess(long, double.share())
        val purposeCode = int
        val attractivity = double
        val location = StandardLocation(
            locationId = locationId,
            position = coordinate,
            zone = zoneConverter(locationId.zoneId),
            roadAccess = roadAccess,
        )
        if (purposeCode == LocationBinaryRecord.NO_PURPOSE) return location
        val purpose = requireNotNull(purposes) {
            "Location $locationId is an opportunity, reading its purpose requires the activity type code plan"
        }.decode(purposeCode)
        return OpportunityLocation(location, purpose, attractivity)
    }
}
