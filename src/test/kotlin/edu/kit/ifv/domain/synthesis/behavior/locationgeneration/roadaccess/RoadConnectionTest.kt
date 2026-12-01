package edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess

import edu.kit.ifv.LinkInfo
import edu.kit.ifv.NodeId
import edu.kit.ifv.Srid
import edu.kit.ifv.VisumLinkId
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.road.LocatableGraph
import edu.kit.ifv.domain.shared.location.road.NearestLinkLocatableGraph
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.units.meters
import edu.kit.ifv.units.share
import org.jgrapht.Graph
import org.jgrapht.graph.DefaultDirectedGraph
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val UTM = Srid.ETRS89_UTM32N.code
private const val X0 = 450_000.0
private const val Y0 = 5_430_000.0

class RoadConnectionTest {
    private val factory = GeometryFactory(PrecisionModel(), UTM)

    private fun utm(x: Double, y: Double): Point = factory.createPoint(Coordinate(X0 + x, Y0 + y))

    private val placed = utm(300.0, 40.0)
    private val expectedRoadAccess = RoadAccess(1L, 0.3.share())
    private val inverseExpectedRoadAccess = RoadAccess(-1L, 0.3.share())

    // link 1 from a to b along the x axis, link -1 the opposite direction
    private val network = DefaultDirectedGraph<VisumNode, LinkInfo>(LinkInfo::class.java).apply {
        val a = VisumNode(NodeId(1), utm(0.0, 0.0))
        val b = VisumNode(NodeId(2), utm(1000.0, 0.0))
        listOf(a, b).forEach { addVertex(it) }
        addEdge(a, b, LinkInfo(id = VisumLinkId(1)))
        addEdge(b, a, LinkInfo(id = VisumLinkId(-1)))
    }

    /** Matches every point to [access] of [network]. */
    private fun fixedAccess(access: RoadAccess): LocatableGraph =
        object : LocatableGraph, Graph<VisumNode, LinkInfo> by network {
            override fun roadAccessFor(point: Point, zoneId: ZoneId) = access
        }

    @Test
    fun `snapped point is the road access position on the link`() {
        val connection = RoadConnection(NearestLinkLocatableGraph(network, UTM), snapToRoad = true)

        val connected = connection.connect(placed, ZoneId.INVALID, UTM, Random(1))


        assertEquals(expectedRoadAccess, connected.roadAccess)
        assertEquals(X0 + 300.0, connected.point.x, 1e-3)
        assertEquals(Y0, connected.point.y, 1e-3)
    }

    @Test
    fun `position follows the direction of the link id`() {
        val connection = RoadConnection(fixedAccess(inverseExpectedRoadAccess), snapToRoad = true)

        val connected = connection.connect(placed, ZoneId.INVALID, UTM, Random(1))

        assertEquals(X0 + 700.0, connected.point.x, 1e-3)
    }

    @Test
    fun `unknown links keep the placed point`() {
        val connection = RoadConnection(fixedAccess(RoadAccess(99L, 0.5.share())), snapToRoad = true)

        assertEquals(placed, connection.connect(placed, ZoneId.INVALID, UTM, Random(1)).point)
    }

    @Test
    fun `non-snapped point keeps the placed point`() {
        val connection = RoadConnection(NearestLinkLocatableGraph(network, UTM), snapToRoad = false)

        val connected = connection.connect(placed, ZoneId.INVALID, UTM, Random(1))

        assertEquals(expectedRoadAccess, connected.roadAccess)
        assertEquals(X0 + 300.0, connected.point.x, 1e-3)
        assertEquals(Y0 + 40.0, connected.point.y, 1e-3)
    }

    @Test
    fun `snapped point with lateral distance`() {
        val connection = RoadConnection(
            NearestLinkLocatableGraph(network, UTM),
            snapToRoad = true,
            maxLateralDistance = 5.meters
        )

        val connected = connection.connect(placed, ZoneId.INVALID, UTM, Random(1))

        assertEquals(expectedRoadAccess, connected.roadAccess)
        assertEquals(X0 + 300.0, connected.point.x, 1e-3)
        assertTrue(connected.point.y in Y0 -5.0 .. Y0 + 5.0)
    }
}
