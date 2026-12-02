package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.LinkInfo
import edu.kit.ifv.VisumNode
import edu.kit.ifv.core.datastructure.kdtree.ReadOnlyKDTree
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.linkLines
import edu.kit.ifv.toSrid
import org.jgrapht.Graph
import org.locationtech.jts.geom.LineString
import org.locationtech.jts.geom.Point

/**
 * A [LocatableGraph] that approximates the closest edge of a location by the edge with the closest midpoint.
 * The road access is the closest point on that edge.
 *
 * Both directions of a link share the same geometry, so only one of them is used: the one with the positive id if
 * present. Links without an id are ignored.
 *
 * @param srid metric CRS used for the distance calculation.
 */
class MidpointLocatableGraph(private val graph: Graph<VisumNode, LinkInfo>, private val srid: Int) :
    Graph<VisumNode, LinkInfo> by graph,
    LocatableGraph {

    private val lines: List<LineString> = graph.linkLines(srid)

    private val edgeKdTree: ReadOnlyKDTree<Pair<Point, LineString>> by lazy {
        ReadOnlyKDTree(lines.map { it.centroid to it }, { it.first.x }, { it.first.y })
    }

    // The closest midpoint does not necessarily represent the closest edge, but it is good enough for approximation.
    override fun roadAccessFor(point: Point, zoneId: ZoneId): RoadAccess? {
        if (lines.isEmpty()) return null
        val utm = point.toSrid(srid)
        val (_, line) = edgeKdTree.nearestNeighbor(utm) { doubleArrayOf(it.x, it.y) }
        return line.roadAccessOf(utm)
    }
}
