package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.LinkInfo
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.toSrid
import edu.kit.ifv.units.Distance
import org.jgrapht.Graph
import org.jgrapht.graph.AsSubgraph
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.LineString
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.prep.PreparedGeometry
import org.locationtech.jts.geom.prep.PreparedGeometryFactory
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Which links of the network belong to the subgraph of a zone. */
sealed interface ZoneLinkSelection {
    /** Only links lying completely inside the zone polygon. */
    data object Contained : ZoneLinkSelection

    /** All links touching or crossing the zone polygon. */
    data object Touching : ZoneLinkSelection

    /** Links with at least [length] of their length inside the zone polygon. */
    data class MinLengthInZone(val length: Distance) : ZoneLinkSelection
}

/** Where on the selected link the location is matched. */
enum class ZoneRoadPosition {
    /** The closest point of the link, even if it lies outside the zone polygon. */
    NEAREST_ON_LINK,

    /** The closest point of the part of the link inside the zone polygon. */
    WITHIN_ZONE,
}

/**
 * A [LocatableGraph] that matches a location only to links of the zone the location belongs to.
 *
 * For each zone a subgraph is created on first use, containing the links chosen by [linkSelection]; within it the
 * nearest link is searched like in [NearestLinkLocatableGraph]. [roadPosition] decides whether the matched point
 * may lie outside the zone polygon on links crossing the zone border.
 *
 * Locations of zones without polygon or without any selected link are matched to the nearest link of the whole
 * network.
 *
 * @param graph the road network.
 * @param zonePolygon polygon of a zone by its id (with SRID set), or `null` if the zone has none.
 * @param srid metric CRS used for distances and lengths.
 */
class ZonedLocatableGraph(
    private val graph: Graph<VisumNode, LinkInfo>,
    private val zonePolygon: (ZoneId) -> Geometry?,
    private val srid: Int,
    private val linkSelection: ZoneLinkSelection = ZoneLinkSelection.Touching,
    private val roadPosition: ZoneRoadPosition = ZoneRoadPosition.NEAREST_ON_LINK,
) : Graph<VisumNode, LinkInfo> by graph,
    LocatableGraph {

    private class ZoneNetwork(val polygon: Geometry, val links: NearestLinkLocatableGraph)

    private val wholeNetwork = NearestLinkLocatableGraph(graph, srid)
    private val linksByAbsoluteId by lazy {
        graph.edgeSet().filter { it.id != null }.groupBy { abs(it.id!!.toLong()) }
    }
    private val zoneNetworks = ConcurrentHashMap<ZoneId, Optional<ZoneNetwork>>()

    /** The subgraph used for [zoneId], or `null` if the whole network is used for it. */
    fun subgraphOf(zoneId: ZoneId): Graph<VisumNode, LinkInfo>? = zoneNetwork(zoneId)?.links

    override fun roadAccessFor(point: Point, zoneId: ZoneId): RoadAccess? {
        val zone = zoneNetwork(zoneId) ?: return wholeNetwork.nearestRoadAccess(point)
        val metric = point.toSrid(srid)
        val line = zone.links.nearestLine(metric) ?: return wholeNetwork.nearestRoadAccess(point)
        return when (roadPosition) {
            ZoneRoadPosition.NEAREST_ON_LINK -> line.roadAccessOf(metric)

            ZoneRoadPosition.WITHIN_ZONE -> {
                val inZone = line.intersection(zone.polygon)
                line.roadAccessOf(metric, along = if (inZone.isEmpty) line else inZone)
            }
        }
    }

    private fun zoneNetwork(zoneId: ZoneId): ZoneNetwork? =
        zoneNetworks.computeIfAbsent(zoneId) { Optional.ofNullable(buildZoneNetwork(it)) }.orElse(null)

    private fun buildZoneNetwork(zoneId: ZoneId): ZoneNetwork? {
        val polygon = zonePolygon(zoneId)?.toSrid(srid) ?: return null
        val prepared = PreparedGeometryFactory.prepare(polygon)
        val edges = wholeNetwork.linesIntersecting(polygon.envelopeInternal)
            .filter { isSelected(it, polygon, prepared) }
            .flatMap { linksByAbsoluteId[abs(it.userData as Long)].orEmpty() }
            .toSet()
        if (edges.isEmpty()) return null
        val nodes = edges.flatMap { listOf(graph.getEdgeSource(it), graph.getEdgeTarget(it)) }.toSet()
        return ZoneNetwork(polygon, NearestLinkLocatableGraph(AsSubgraph(graph, nodes, edges), srid))
    }

    private fun isSelected(line: LineString, polygon: Geometry, prepared: PreparedGeometry): Boolean =
        when (linkSelection) {
            ZoneLinkSelection.Contained -> prepared.covers(line)

            ZoneLinkSelection.Touching -> prepared.intersects(line)

            is ZoneLinkSelection.MinLengthInZone ->
                prepared.intersects(line) && line.intersection(polygon).length >= linkSelection.length.inMeters
        }
}
