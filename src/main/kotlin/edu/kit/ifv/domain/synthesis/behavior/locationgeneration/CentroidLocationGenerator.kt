package edu.kit.ifv.domain.synthesis.behavior.locationgeneration

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess.ConnectedPoint
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess.RoadConnection
import edu.kit.ifv.toSrid
import edu.kit.ifv.units.Distance
import org.locationtech.jts.geom.Coordinate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Generates locations at uniformly random points within [radius] around the zone centroid, ignoring land use.
 * Road access via [roadConnection] like [LandUseLocationGenerator].
 *
 * @param srid metric CRS in which the [radius] is applied.
 */
class CentroidLocationGenerator<Z : HasRegionType>(
    private val radius: Distance,
    private val srid: Int,
    private val roadConnection: RoadConnection? = null,
) : LocationGenerator<Zone<Z>, Any?> {

    override fun generate(zone: Zone<Z>, purpose: Any?, count: Int, random: Random): List<StandardLocation> {
        if (count <= 0) return emptyList()
        val centroid = zone.centroidLocation.toSrid(srid)
        return List(count) {
            val distance = radius.inMeters * sqrt(random.nextDouble())
            val angle = 2 * PI * random.nextDouble()
            val c = Coordinate(centroid.x + distance * cos(angle), centroid.y + distance * sin(angle))
            val point = centroid.factory.createPoint(c).also { it.srid = srid }
            val connected = roadConnection?.connect(point, zone.zoneId, srid, random)
                ?: ConnectedPoint(point, RoadAccess.INVALID)
            StandardLocation(LocationId.next(zone), connected.point.toSrid(LOCATION_SRID), zone, connected.roadAccess)
        }
    }
}
