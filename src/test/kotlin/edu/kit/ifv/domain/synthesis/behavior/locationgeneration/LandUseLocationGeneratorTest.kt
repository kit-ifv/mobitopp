package edu.kit.ifv.domain.synthesis.behavior.locationgeneration

import edu.kit.ifv.AllowNewLocations
import edu.kit.ifv.LandUseModel
import edu.kit.ifv.LandUseZone
import edu.kit.ifv.LinkInfo
import edu.kit.ifv.NodeId
import edu.kit.ifv.Srid
import edu.kit.ifv.VisumLinkId
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.NearestLinkLocatableGraph
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasGeometricEmbedding
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.LandUseIndex
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.PurposeWeights
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.ZoneGeometryProvider
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.Building
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.BuildingPlacement
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.BuildingPlacementByType
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.PlacementStrategy
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.UniformPointInArea
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.randomPointsIn
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess.RoadConnection
import edu.kit.ifv.toSrid
import edu.kit.ifv.units.meters
import org.jgrapht.graph.DefaultDirectedGraph
import org.junit.jupiter.api.extension.ExtendWith
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val UTM = Srid.ETRS89_UTM32N.code
private const val X0 = 450_000.0
private const val Y0 = 5_430_000.0
private const val SIZE = 1000.0

// positions are WGS84 and checked in UTM again; this round trip shifts points by about 9 mm
private const val ROUND_TRIP = 0.05

private val factory = GeometryFactory(PrecisionModel(), UTM)

private fun rect(x1: Double, y1: Double, x2: Double, y2: Double): Geometry = factory.createPolygon(
    arrayOf(
        Coordinate(X0 + x1, Y0 + y1),
        Coordinate(X0 + x2, Y0 + y1),
        Coordinate(X0 + x2, Y0 + y2),
        Coordinate(X0 + x1, Y0 + y2),
        Coordinate(X0 + x1, Y0 + y1),
    ),
)

private fun utmPoint(x: Double, y: Double): Point = factory.createPoint(Coordinate(X0 + x, Y0 + y))

private class Attributes(override val geometry: Geometry) :
    HasGeometricEmbedding,
    HasRegionType {
    override val regionType: RegionType = RegioStaR17.URBAN_AREA_METRO
}

private class TestZone(id: Int, override val attributes: Attributes) : Zone<Attributes> {
    override val id: LocationId = LocationId.create(id.toZoneId())
    override val centroidLocation: Point get() = attributes.centroid
}

private enum class Purpose { HOME, WORK, SHOP }

private const val RESIDENTIAL = 1
private const val INDUSTRIAL = 2

/** The position converted back to the metric CRS of the test geometries. */
private val StandardLocation.utm: Point get() = position.toSrid(UTM)

@ExtendWith(AllowNewLocations::class) // calls the location generators directly
class LandUseLocationGeneratorTest {
    private val zone = TestZone(1, Attributes(rect(0.0, 0.0, SIZE, SIZE)))

    // left half residential, right half industrial
    private val landUse = LandUseModel(
        listOf(
            LandUseZone(RESIDENTIAL, rect(-100.0, -100.0, SIZE / 2, SIZE + 100)),
            LandUseZone(INDUSTRIAL, rect(SIZE / 2, -100.0, SIZE + 100, SIZE + 100)),
        ),
    )

    private val weights = PurposeWeights<Purpose, Int> { purpose, type ->
        when {
            purpose == Purpose.HOME && type == RESIDENTIAL -> 1.0
            purpose == Purpose.WORK && type == INDUSTRIAL -> 1.0
            else -> 0.0
        }
    }

    private fun generator(placement: PlacementStrategy = UniformPointInArea, roadConnection: RoadConnection? = null) =
        LandUseLocationGenerator<Attributes, Purpose, Int>(
            LandUseIndex(landUse, UTM),
            weights,
            ZoneGeometryProvider.fromAttributes(),
            UTM,
            placement,
            roadConnection,
        )

    @Test
    fun `locations follow the land use weights of the purpose`() {
        val generator = generator()

        val homes = generator.generate(zone, Purpose.HOME, 200, Random(1))
        val works = generator.generate(zone, Purpose.WORK, 200, Random(1))

        assertEquals(200, homes.size)
        assertEquals(200, works.size)
        assertTrue(homes.all { it.utm.x - X0 in 0.0..SIZE / 2 && it.utm.y - Y0 in 0.0..SIZE })
        assertTrue(works.all { it.utm.x - X0 in SIZE / 2..SIZE && it.utm.y - Y0 in 0.0..SIZE })
        assertTrue((homes + works).all { it.zoneId == zone.zoneId })
        assertEquals(400, (homes + works).map { it.id }.distinct().size)
        assertTrue(homes.all { it.attributes.roadAccess == RoadAccess.INVALID })
    }

    @Test
    fun `land use is drawn by area when no land use has a positive weight`() {
        val shops = generator().generate(zone, Purpose.SHOP, 50, Random(1))

        assertEquals(50, shops.size)
        assertTrue(shops.any { it.utm.x - X0 < SIZE / 2 } && shops.any { it.utm.x - X0 > SIZE / 2 })
        assertTrue(shops.all { zone.attributes.contains(it.utm) })
    }

    @Test
    fun `same random seed gives the same locations`() {
        val a = generator().generate(zone, Purpose.HOME, 20, Random(7)).map { it.position.coordinate }
        val b = generator().generate(zone, Purpose.HOME, 20, Random(7)).map { it.position.coordinate }
        val c = generator().generate(zone, Purpose.HOME, 20, Random(8)).map { it.position.coordinate }

        assertEquals(a, b)
        assertTrue(a != c)
    }

    // horizontal road through the middle of the zone from x=0 to x=SIZE, plus its opposite direction
    private val roads = NearestLinkLocatableGraph(
        DefaultDirectedGraph<VisumNode, LinkInfo>(LinkInfo::class.java).apply {
            val west = VisumNode(NodeId(1), utmPoint(0.0, SIZE / 2))
            val east = VisumNode(NodeId(2), utmPoint(SIZE, SIZE / 2))
            addVertex(west)
            addVertex(east)
            addEdge(west, east, LinkInfo(id = VisumLinkId(5)))
            addEdge(east, west, LinkInfo(id = VisumLinkId(-5)))
        },
        UTM,
    )

    @Test
    fun `locations get access to the nearest road and keep their coordinate`() {
        val homes = generator(roadConnection = RoadConnection(roads)).generate(zone, Purpose.HOME, 100, Random(1))

        homes.forEach {
            val access = it.attributes.roadAccess
            assertEquals(5L, access.roadId)
            assertEquals((it.utm.x - X0) / SIZE, access.position.toDouble(), 1e-6)
        }
        assertTrue(homes.any { abs(it.utm.y - Y0 - SIZE / 2) > 10.0 })
    }

    @Test
    fun `locations can be snapped to the road`() {
        val snapping = RoadConnection(roads, snapToRoad = true)
        val homes = generator(roadConnection = snapping).generate(zone, Purpose.HOME, 50, Random(1))

        assertTrue(homes.all { abs(it.utm.y - Y0 - SIZE / 2) < ROUND_TRIP })
        assertTrue(homes.all { it.attributes.roadAccess.roadId == 5L })
        assertTrue(homes.all { it.utm.x - X0 in 0.0..SIZE / 2 })
    }

    @Test
    fun `snapped locations can get a random lateral distance`() {
        val connection = RoadConnection(roads, snapToRoad = true, maxLateralDistance = 10.meters)
        val homes = generator(roadConnection = connection).generate(zone, Purpose.HOME, 200, Random(1))

        homes.forEach {
            val offset = it.utm.y - Y0 - SIZE / 2
            assertTrue(abs(offset) <= 10.0 + ROUND_TRIP)
            assertEquals(5L, it.attributes.roadAccess.roadId)
        }
        assertTrue(homes.any { it.utm.y - Y0 > SIZE / 2 } && homes.any { it.utm.y - Y0 < SIZE / 2 })
    }

    @Test
    fun `lateral distance requires snapping`() {
        assertFailsWith<IllegalArgumentException> { RoadConnection(roads, maxLateralDistance = 10.meters) }
    }

    private val footprints = LandUseModel(
        listOf(
            LandUseZone("house", rect(100.0, 100.0, 120.0, 120.0)),
            LandUseZone("house", rect(300.0, 700.0, 330.0, 720.0)),
            LandUseZone("apartments", rect(200.0, 400.0, 260.0, 440.0)),
            LandUseZone("factory", rect(700.0, 400.0, 800.0, 500.0)),
        ),
    )
    private val buildings = Building.fromFootprints(footprints, UTM)

    // in WGS84 like the generated positions, converted the same way
    private fun centroidsOf(type: String) =
        footprints.filter { it.type == type }.map { it.area.centroid.toSrid(LOCATION_SRID).coordinate }.toSet()

    @Test
    fun `locations are placed at centroids of buildings of the selected land use`() {
        val generator = generator(placement = BuildingPlacement(buildings.map { it.second }))

        val homes = generator.generate(zone, Purpose.HOME, 100, Random(1))
        val works = generator.generate(zone, Purpose.WORK, 20, Random(1))

        assertEquals(centroidsOf("house") + centroidsOf("apartments"), homes.map { it.position.coordinate }.toSet())
        assertEquals(centroidsOf("factory"), works.map { it.position.coordinate }.toSet())
    }

    @Test
    fun `removed buildings receive at most one location`() {
        val houses = buildings.filter { it.first == "house" }.map { it.second }
        val placement = BuildingPlacement(houses, keepDrawnBuildings = false)

        val locations = generator(placement = placement).generate(zone, Purpose.HOME, 3, Random(1))
        val homes = locations.map { it.position.coordinate }

        // both houses once, the third location falls back to a random point of the sub-area
        assertEquals(centroidsOf("house"), homes.filter { it in centroidsOf("house") }.toSet())
        assertEquals(2, homes.count { it in centroidsOf("house") })
        assertTrue(locations.single { it.position.coordinate !in centroidsOf("house") }.utm.x - X0 in 0.0..SIZE / 2)
    }

    @Test
    fun `building types can be kept or removed separately`() {
        val placement = BuildingPlacementByType(buildings) { type -> type != "house" }

        val homes = generator(placement = placement)
            .generate(zone, Purpose.HOME, 50, Random(1))
            .map { it.position.coordinate }

        // houses are removed after one household, the apartment block takes all others
        assertTrue(centroidsOf("house").all { house -> homes.count { it == house } <= 1 })
        assertTrue(homes.all { it in centroidsOf("house") + centroidsOf("apartments") })
        assertTrue(homes.count { it in centroidsOf("apartments") } >= 48)
    }

    @Test
    fun `sub area without buildings falls back to uniform placement`() {
        val homes = generator(placement = BuildingPlacement(emptyList())).generate(zone, Purpose.HOME, 30, Random(1))
        assertTrue(homes.all { it.utm.x - X0 in 0.0..SIZE / 2 })
    }

    @Test
    fun `output is converted to WGS84`() {
        val homes = generator().generate(zone, Purpose.HOME, 5, Random(1))
        assertTrue(homes.all { it.position.srid == Srid.WGS84.code })
        // UTM 32N around (450000, 5430000) is roughly 8.3 E / 49.0 N
        assertTrue(homes.all { it.position.x in 8.0..9.0 && it.position.y in 48.5..49.5 })
    }

    @Test
    fun `random points respect holes`() {
        val outer = rect(0.0, 0.0, 100.0, 100.0)
        val hole = rect(25.0, 25.0, 75.0, 75.0)
        val ring = outer.difference(hole)
        val random = Random(3)

        val points = randomPointsIn(ring, 2000, random)

        assertTrue(points.all { ring.covers(it) })
        assertTrue(points.none { hole.contains(it) })
        // uniform: share of points in the left quarter strip equals its area share (2500 / 7500)
        val leftStrip = points.count { it.x - X0 < 25.0 }.toDouble() / points.size
        assertEquals(1.0 / 3.0, leftStrip, 0.05)
    }
}
