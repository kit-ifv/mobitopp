package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.JTSConverter
import edu.kit.ifv.LinkInfo
import edu.kit.ifv.NodeId
import edu.kit.ifv.Srid
import edu.kit.ifv.VisumLinkId
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.zone.ZoneId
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

class MidpointLocatableGraphTest {
    private val factory = GeometryFactory(PrecisionModel(), UTM)

    private fun utm(x: Double, y: Double): Point = factory.createPoint(Coordinate(X0 + x, Y0 + y))

    // two parallel links 100 m apart, nodes given in WGS84 like the net file parser produces them
    private val network = DefaultDirectedGraph<VisumNode, LinkInfo>(LinkInfo::class.java).apply {
        fun link(id: Int, y: Double) {
            val from = VisumNode(NodeId(2 * id), JTSConverter.convertPoint(utm(0.0, y), Srid.WGS84.code))
            val to = VisumNode(NodeId(2 * id + 1), JTSConverter.convertPoint(utm(1000.0, y), Srid.WGS84.code))
            addVertex(from)
            addVertex(to)
            addEdge(from, to, LinkInfo(id = VisumLinkId(id)))
        }
        link(1, 0.0)
        link(2, 100.0)
    }

    @Test
    fun `road access is the closest point on the link with the closest midpoint`() {
        val access = MidpointLocatableGraph(network, UTM).roadAccessFor(utm(250.0, 80.0), ZoneId.INVALID)!!

        assertEquals(2L, access.roadId)
        assertEquals(0.25, access.position.toDouble(), 1e-3)
    }

    @Test
    fun `nodes in WGS84 and locations in UTM are compared in the same CRS`() {
        val graph = MidpointLocatableGraph(network, UTM)

        assertEquals(1L, graph.roadAccessFor(utm(500.0, 20.0), ZoneId.INVALID)!!.roadId)
        assertEquals(2L, graph.roadAccessFor(utm(500.0, 70.0), ZoneId.INVALID)!!.roadId)
    }
}
