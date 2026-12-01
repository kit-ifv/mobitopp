package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.LinkInfo
import edu.kit.ifv.NodeId
import edu.kit.ifv.Srid
import edu.kit.ifv.VisumLinkId
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.units.meters
import org.jgrapht.graph.DefaultDirectedGraph
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private val UTM = Srid.ETRS89_UTM32N.code
private const val X0 = 450_000.0
private const val Y0 = 5_430_000.0

/**
 * Zone A covers x 0..500, zone B x 500..1000 (y 0..1000 for both). Zone C has a polygon without links.
 *
 * - link 1: (100,500)-(400,500), completely in A
 * - link 2: (400,800)-(900,800), 100 m in A, 400 m in B
 * - link 3: (600,200)-(900,200), completely in B
 */
class ZonedLocatableGraphTest {
    private val factory = GeometryFactory(PrecisionModel(), UTM)

    private fun utm(x: Double, y: Double): Point = factory.createPoint(Coordinate(X0 + x, Y0 + y))

    private fun rect(x1: Double, y1: Double, x2: Double, y2: Double): Geometry = factory.createPolygon(
        arrayOf(utm(x1, y1), utm(x2, y1), utm(x2, y2), utm(x1, y2), utm(x1, y1)).map { it.coordinate }.toTypedArray(),
    )

    private val zoneA = 1.toZoneId()
    private val zoneB = 2.toZoneId()
    private val zoneC = 3.toZoneId()
    private val polygons = mapOf(
        zoneA to rect(0.0, 0.0, 500.0, 1000.0),
        zoneB to rect(500.0, 0.0, 1000.0, 1000.0),
        zoneC to rect(5000.0, 5000.0, 6000.0, 6000.0),
    )

    private val network = DefaultDirectedGraph<VisumNode, LinkInfo>(LinkInfo::class.java).apply {
        fun link(id: Int, x1: Double, y1: Double, x2: Double, y2: Double) {
            val from = VisumNode(NodeId(2 * id), utm(x1, y1))
            val to = VisumNode(NodeId(2 * id + 1), utm(x2, y2))
            addVertex(from)
            addVertex(to)
            addEdge(from, to, LinkInfo(id = VisumLinkId(id)))
            addEdge(to, from, LinkInfo(id = VisumLinkId(-id)))
        }
        link(1, 100.0, 500.0, 400.0, 500.0)
        link(2, 400.0, 800.0, 900.0, 800.0)
        link(3, 600.0, 200.0, 900.0, 200.0)
    }

    private fun graph(selection: ZoneLinkSelection, position: ZoneRoadPosition = ZoneRoadPosition.NEAREST_ON_LINK) =
        ZonedLocatableGraph(network, polygons::get, UTM, selection, position)

    private fun location(zone: ZoneId, point: Point) =
        StandardLocation.createTestLocation(LocationId.create(zone, 1), position = point)

    // nearest link overall is link 2 (20 m), link 1 is about 284 m away
    private val pointInA = utm(450.0, 780.0)

    @Test
    fun `contained keeps only links completely inside the zone`() {
        assertEquals(1L, graph(ZoneLinkSelection.Contained).linkIdFor(location(zoneA, pointInA)))
    }

    @Test
    fun `touching keeps links crossing the zone border`() {
        assertEquals(2L, graph(ZoneLinkSelection.Touching).linkIdFor(location(zoneA, pointInA)))
    }

    @Test
    fun `minimum length in zone decides about crossing links`() {
        val long = graph(ZoneLinkSelection.MinLengthInZone(150.meters))
        val short = graph(ZoneLinkSelection.MinLengthInZone(50.meters))

        assertEquals(1L, long.linkIdFor(location(zoneA, pointInA)))
        assertEquals(2L, short.linkIdFor(location(zoneA, pointInA)))
    }

    @Test
    fun `subgraph contains both directions of the selected links`() {
        val subgraph = assertNotNull(graph(ZoneLinkSelection.Contained).subgraphOf(zoneA))

        assertEquals(setOf(1, -1), subgraph.edgeSet().map { it.id!!.id }.toSet())
    }

    @Test
    fun `road access can be restricted to the part of the link inside the zone`() {
        // closest point of link 2 to (550,760) in zone B is (550,800), but treat the point as belonging to zone A
        val point = utm(550.0, 760.0)

        val accepted = graph(ZoneLinkSelection.Touching).roadAccessFor(point, zoneA)
        val snapped = graph(ZoneLinkSelection.Touching, ZoneRoadPosition.WITHIN_ZONE).roadAccessFor(point, zoneA)

        assertEquals(2L, accepted!!.roadId)
        assertEquals(0.3, accepted.position.toDouble(), 1e-6)
        assertEquals(2L, snapped!!.roadId)
        assertEquals(0.2, snapped.position.toDouble(), 1e-6) // zone border at x = 500
    }

    @Test
    fun `zones without polygon or links use the whole network`() {
        val graph = graph(ZoneLinkSelection.Contained)
        val unknownZone = 99.toZoneId()

        assertNull(graph.subgraphOf(zoneC))
        assertNull(graph.subgraphOf(unknownZone))
        assertEquals(2L, graph.linkIdFor(location(zoneC, pointInA)))
        assertEquals(2L, graph.linkIdFor(location(unknownZone, pointInA)))
    }

    @Test
    fun `point in zone B finds only links of zone B`() {
        // link 1 would be nearest overall (60 m), but it is not part of zone B
        val access = graph(ZoneLinkSelection.Contained).roadAccessFor(utm(460.0, 500.0), zoneB)

        assertEquals(3L, access?.roadId)
    }
}
