package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.domain.shared.location.zone.ZoneId
import org.locationtech.jts.geom.Point

/**
 * Matches a point of a zone to a [RoadAccess] to the road network.
 *
 * A [RoadAccess] is described by the link on which the network can be accessed and a relative position along it.
 * A relative position of 0 refers to the link source, 1 refers to the links target
 * and any intermediate relative positions are interpolated along its length.
 */
interface RoadAccessLocator {
    /** Returns the road access for [point] located in zone [zoneId], or `null` if no link is available. */
    fun roadAccessFor(point: Point, zoneId: ZoneId): RoadAccess?
}
