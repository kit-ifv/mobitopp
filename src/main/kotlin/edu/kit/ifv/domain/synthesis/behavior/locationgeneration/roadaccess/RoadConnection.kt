package edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess

import edu.kit.ifv.domain.shared.location.road.LocatableGraph
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.toSrid
import edu.kit.ifv.units.Distance
import org.locationtech.jts.geom.Point
import org.locationtech.jts.math.Vector2D
import kotlin.random.Random

data class ConnectedPoint(val point: Point, val roadAccess: RoadAccess)

/**
 * Connects a placed point to the road access found on [roads] network.
 *
 * - With [snapToRoad]=false, the previously drawn point is not changed.
 *   The the road access merely records the accessed link and the relative access position along its length.
 * - With [snapToRoad]=true the given point is moved onto the road access point.
 *   [RoadAccess.position] is interpolated on the straight line between the link's source and target node.
 * - With [snapToRoad]=true and [maxLateralDistance]=true,
 *   the point is additionally moved orthogonal to the link by a random distance up to [maxLateralDistance].
 *
 * Points without any road access keep their coordinate and [RoadAccess.INVALID].
 */
class RoadConnection(
    private val roads: LocatableGraph,
    private val snapToRoad: Boolean = false,
    private val maxLateralDistance: Distance? = null,
) {
    init {
        require(maxLateralDistance == null || snapToRoad) { "A random lateral distance requires snapToRoad" }
    }

    /** Connects [point] of zone [zoneId] to a [RoadAccess].
     * @param srid: defines CRS for given point and resulting potentiall updated point + road access.
     */
    fun connect(point: Point, zoneId: ZoneId, srid: Int, random: Random): ConnectedPoint {
        val access = roads.roadAccessFor(point, zoneId) ?: return ConnectedPoint(point, RoadAccess.INVALID)
        val ends = linkEnds[access.roadId].takeIf { snapToRoad }
        return ConnectedPoint(ends?.let { snapped(it, access, srid, random) } ?: point, access)
    }

    /** The point of [access] on the link from source to target node ([ends]), moved beside the road if configured. */
    private fun snapped(ends: Pair<Point, Point>, access: RoadAccess, srid: Int, random: Random): Point {
        val source = ends.first.toSrid(srid)
        val target = ends.second.toSrid(srid)
        val along = Vector2D(source.coordinate, target.coordinate)
        var placed = Vector2D(source.coordinate).add(along.multiply(access.position.toDouble()))

        // add lateral shift orthogonal to link Lateral distance in [0, maxLateralDistance)
        val lateral = maxLateralDistance?.let { random.nextDouble() * it.inMeters } ?: 0.0
        if (lateral > 0.0 && along.length() > 0.0) {
            val side = if (random.nextBoolean()) 1.0 else -1.0
            placed = placed.add(along.normalize().rotateByQuarterCircle(1).multiply(lateral * side))
        }
        return source.factory.createPoint(placed.toCoordinate()).also { it.srid = srid }
    }

    private val linkEnds: Map<Long, Pair<Point, Point>> by lazy {
        roads.edgeSet().filter { it.id != null }.associate {
            it.id!!.toLong() to (roads.getEdgeSource(it).coordinate to roads.getEdgeTarget(it).coordinate)
        }
    }
}
