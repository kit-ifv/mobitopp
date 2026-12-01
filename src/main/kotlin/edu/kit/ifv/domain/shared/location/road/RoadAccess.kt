package edu.kit.ifv.domain.shared.location.road
import edu.kit.ifv.linkId
import edu.kit.ifv.relativePositionOf
import edu.kit.ifv.units.UnitIntervalValue
import edu.kit.ifv.units.share
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.LineString
import org.locationtech.jts.geom.Point

/** Access of a location to the road network: the link [roadId] and the relative [position] along it. */
data class RoadAccess(val roadId: Long, val position: UnitIntervalValue) {
    companion object {
        val INVALID = RoadAccess(Long.MIN_VALUE, 0.5.share())
    }
}

/**
 * Road access of a [point] on this link line created by [edu.kit.ifv.linkLines] (mobiToppIO): the relative position from source (0)
 * to target (1) node of the point of [along] closest to [point], where [along] is the whole line or a part of it, e.g.
 * the part inside a zone.
 */
internal fun LineString.roadAccessOf(point: Point, along: Geometry = this): RoadAccess =
    RoadAccess(linkId, relativePositionOf(point, along).share())
