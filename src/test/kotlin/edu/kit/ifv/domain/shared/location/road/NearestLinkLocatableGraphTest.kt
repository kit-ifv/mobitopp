package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.JTSConverter
import edu.kit.ifv.LinkInfo
import edu.kit.ifv.NodeId
import edu.kit.ifv.Srid
import edu.kit.ifv.VisumLinkId
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import org.jgrapht.graph.DefaultDirectedGraph
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel
import kotlin.test.Test
import kotlin.test.assertEquals

private val UTM = Srid.ETRS89_UTM32N.code
private const val X0 = 450_000.0
private const val Y0 = 5_430_000.0

class NearestLinkLocatableGraphTest {
    private val factory = GeometryFactory(PrecisionModel(), UTM)

    private fun utm(x: Double, y: Double): Point = factory.createPoint(Coordinate(X0 + x, Y0 + y))

    private fun location(point: Point) = StandardLocation.createTestLocation(LocationId(1), position = point)

    // long link 1 along the x axis, short link 2 above its east end; its midpoint is closer to the test point
    private val network = DefaultDirectedGraph<VisumNode, LinkInfo>(LinkInfo::class.java).apply {
        val a = VisumNode(NodeId(1), utm(0.0, 0.0))
        val b = VisumNode(NodeId(2), utm(1000.0, 0.0))
        val c = VisumNode(NodeId(3), utm(900.0, 100.0))
        val d = VisumNode(NodeId(4), utm(910.0, 100.0))
        listOf(a, b, c, d).forEach { addVertex(it) }
        addEdge(a, b, LinkInfo(id = VisumLinkId(1)))
        addEdge(b, a, LinkInfo(id = VisumLinkId(-1)))
        addEdge(c, d, LinkInfo(id = VisumLinkId(2)))
    }

    @Test
    fun `finds the nearest link, not the link with the nearest midpoint`() {
        val point = utm(900.0, 10.0)

        assertEquals(1L, NearestLinkLocatableGraph(network, UTM).linkIdFor(location(point)))
        assertEquals(2L, MidpointLocatableGraph(network, UTM).linkIdFor(location(point)))
    }

    @Test
    fun `finds the short link when it is nearest`() {
        assertEquals(2L, NearestLinkLocatableGraph(network, UTM).linkIdFor(location(utm(905.0, 90.0))))
    }

    @Test
    fun `converts locations given in WGS84`() {
        val wgs = JTSConverter.convertPoint(utm(300.0, 5.0), Srid.WGS84.code)

        assertEquals(1L, NearestLinkLocatableGraph(network, UTM).linkIdFor(location(wgs)))
    }

    @Test
    fun `returns invalid id for an empty network`() {
        val empty = DefaultDirectedGraph<VisumNode, LinkInfo>(LinkInfo::class.java)

        assertEquals(Long.MIN_VALUE, NearestLinkLocatableGraph(empty, UTM).linkIdFor(location(utm(0.0, 0.0))))
    }
}
