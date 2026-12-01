package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.LinkInfo
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.linkLines
import edu.kit.ifv.toSrid
import org.jgrapht.Graph
import org.locationtech.jts.geom.Envelope
import org.locationtech.jts.geom.LineString
import org.locationtech.jts.geom.Point
import org.locationtech.jts.index.strtree.GeometryItemDistance
import org.locationtech.jts.index.strtree.STRtree

/**
 * A [LocatableGraph] that assigns a location to the link with the smallest point-to-segment distance.
 *
 * Links are indexed as straight lines between their nodes in an [STRtree], in the metric CRS [srid]. Both directions
 * of a link share the same geometry, so only one of them is indexed: the one with the positive id if present.
 * Links without an id are ignored.
 *
 * @param graph the road network.
 * @param srid metric CRS used for the distance calculation.
 */
class NearestLinkLocatableGraph(private val graph: Graph<VisumNode, LinkInfo>, private val srid: Int) :
    Graph<VisumNode, LinkInfo> by graph,
    LocatableGraph {

    private val lines: List<LineString> = graph.linkLines(srid)

    private val linkTree = STRtree().apply {
        lines.forEach { insert(it.envelopeInternal, it) }
        build()
    }

    /** The closest point on the closest link; the zone is not considered. */
    override fun roadAccessFor(point: Point, zoneId: ZoneId): RoadAccess? = nearestRoadAccess(point)

    /** The closest point on the closest link, or `null` if the network has no links. */
    fun nearestRoadAccess(point: Point): RoadAccess? {
        val metric = point.toSrid(srid)
        return nearestLine(metric)?.roadAccessOf(metric)
    }

    /** The closest link line to [point] (already in [srid]); user data is the link id. */
    internal fun nearestLine(point: Point): LineString? =
        linkTree.nearestNeighbour(point.envelopeInternal, point, GeometryItemDistance()) as LineString?

    /** All link lines whose bounding box intersects [envelope] (in [srid]). */
    @Suppress("UNCHECKED_CAST")
    internal fun linesIntersecting(envelope: Envelope): List<LineString> = linkTree.query(envelope) as List<LineString>
}
