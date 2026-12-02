package edu.kit.ifv.application.config.locations

import edu.kit.ifv.AllowNewLocations
import edu.kit.ifv.NetfileParser
import edu.kit.ifv.PolyZoneBuilder
import edu.kit.ifv.Srid
import edu.kit.ifv.VisumLocale
import edu.kit.ifv.core.modelsteps.resources.MapRepository
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationIndex
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasVisumId
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.PurposeLocations
import edu.kit.ifv.readPolyZones
import edu.kit.ifv.units.Hemisphere
import org.junit.jupiter.api.extension.ExtendWith
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel
import kotlin.io.path.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

private class TestAttributes(override val visumId: Int) :
    HasRegionType,
    HasVisumId {
    override val regionType: RegionType = RegioStaR17.URBAN_AREA_METRO
}

private class TestZone(id: Int, override val centroidLocation: Point) : Zone<TestAttributes> {
    override val id: LocationId = LocationId.create(id.toZoneId())
    override val attributes = TestAttributes(id)
}

private val wgs = GeometryFactory(PrecisionModel(), Srid.WGS84.code)

/**
 * Inputs in `src/test/resources/locationgeneration/factory`: two zones side by side, zone 1 lon 8.40..8.41 with
 * residential land use in its west half, zone 2 lon 8.41..8.42 with industrial land use, both lat 49.00..49.01.
 */
@ExtendWith(AllowNewLocations::class) // calls the location generators directly
class LocationServiceFactoryTest {
    private val zone1 = TestZone(1, wgs.createPoint(Coordinate(8.405, 49.005)))
    private val zone2 = TestZone(2, wgs.createPoint(Coordinate(8.415, 49.005)))

    private val houseCentroids = listOf(Coordinate(8.4011, 49.0011), Coordinate(8.4031, 49.0061))

    private fun config(name: String) = LocationGenerationConfig.read(Path("$RESOURCES/$name"))

    private val repository = MapRepository<StandardLocation, LocationId>("locations")

    private val zoneRandoms = mutableMapOf<ZoneId, Random>()

    /** One generator per zone, like `SeededProvider.provideFor(zone)`. */
    private fun zoneRandom(zone: Zone<*>): Random = zoneRandoms.getOrPut(zone.zoneId) { Random(zone.zoneId.value) }

    private fun service(config: String = "buildings.yaml", zones: List<TestZone> = listOf(zone1, zone2)) =
        config(config).createLocationService(zones, LegacyActivityType::valueOf, repository, ::zoneRandom)

    @Test
    fun `home locations are placed in the selected building types and removed after use`() {
        val service = service()

        val homes = List(3) { service.newLocation(LegacyActivityType.HOME, zone1) }

        val atHouses = homes.filter { home -> houseCentroids.any { it.distance(home.position.coordinate) < 1e-6 } }
        assertEquals(2, atHouses.map { it.position.coordinate }.toSet().size)
        // the third household finds no free house and gets a random point of the residential land use
        assertTrue(homes.all { it.position.x in 8.40..8.405 && it.zoneId == zone1.zoneId })
        assertTrue(homes.all { it.position.srid == Srid.WGS84.code })
        assertTrue(repository.elements.none(), "new home locations are not stored by the service")
    }

    @Test
    fun `opportunities of all purposes except home are generated into the repository`() {
        val opportunities = LocationIndex.of<ActivityType>(service().generateOpportunities())

        // PRIVATE_VISIT has no locations (perZone: 0)
        assertEquals(setOf(LegacyActivityType.WORK, LegacyActivityType.SHOPPING), opportunities.purposes)
        assertEquals(emptyList(), opportunities.opportunities(LegacyActivityType.PRIVATE_VISIT))
        val work = opportunities.opportunities(LegacyActivityType.WORK)
        assertEquals(2, opportunities.opportunities(LegacyActivityType.WORK, zone1.zoneId).size)
        assertEquals(2, opportunities.opportunities(LegacyActivityType.WORK, zone2.zoneId).size)
        assertTrue(work.all { it.purpose == LegacyActivityType.WORK && it.attractivity == 1.0 })
        // zone 2 is industrial land use (type 12100.0 in the file matches 12100 in the weights)
        assertTrue(work.filter { it.zoneId == zone2.zoneId }.all { it.position.x in 8.41..8.42 })

        val shopping = opportunities.opportunities(LegacyActivityType.SHOPPING)
        assertEquals(3, shopping.size)
        assertEquals(setOf(zone2.zoneId), opportunities.zonesWith(LegacyActivityType.SHOPPING))

        assertEquals((work + shopping).map { it.id }.toSet(), repository.elements.map { it.id }.toSet())
        assertTrue((work + shopping).all { it.attributes.roadAccess == RoadAccess.INVALID })
    }

    @Test
    fun `sameAs shares the location generation including the building pools`() {
        val service = service()
        fun StandardLocation.atHouse() = houseCentroids.any { it.distance(position.coordinate) < 1e-6 }

        val homes = List(2) { service.newLocation(LegacyActivityType.HOME, zone1) }
        val visit = service.newLocation(LegacyActivityType.PRIVATE_VISIT, zone1)

        // both houses are taken by the homes, the shared pool has no house left for the visit
        assertTrue(homes.all { it.atHouse() })
        assertTrue(!visit.atHouse())
        assertTrue(visit.position.x in 8.40..8.405)
    }

    @Test
    fun `home uses its own land use, other purposes the global one`() {
        val service = service("own-landuse.yaml")

        val homes = List(20) { service.newLocation(LegacyActivityType.HOME, zone1) }
        val work = service.generateOpportunities().filter { it.purpose == LegacyActivityType.WORK }

        // the home land use covers the east half of zone 1, the global residential land use the west half
        assertTrue(homes.all { it.position.x in 8.405..8.41 })
        assertTrue(work.filter { it.zoneId == zone2.zoneId }.all { it.position.x in 8.41..8.42 })
    }

    @Test
    fun `zones and land use from layers of a GeoPackage`() {
        val service = service("gpkg.yaml")

        val homes = List(20) { service.newLocation(LegacyActivityType.HOME, zone1) }

        assertTrue(homes.all { it.position.x in 8.405..8.41 && it.position.y in 49.00..49.01 })
        assertTrue(homes.all { it.position.srid == Srid.WGS84.code })
    }

    @Test
    fun `unknown GeoPackage layers are rejected`() {
        val gpkg = Path("$RESOURCES/inputs.gpkg")
        val config = LocationGenerationConfig(
            GlobalLocationConfig(
                srid = 25832,
                zones = ZoneSource(gpkg, idProperty = "NO", layer = "missing"),
                landUse = TypedGeometrySource(gpkg, "NO", layer = "zones"),
                landUseWeights = LandUseWeightsConfig(weights = mapOf("1" to 1.0)),
            ),
            HomeLocationConfig(location = RandomInLandUse),
        )
        val service = config.createLocationService(listOf(zone1), LegacyActivityType::valueOf, repository, ::zoneRandom)

        val error = assertFails { service.newLocation(LegacyActivityType.HOME, zone1) }
        assertTrue(error.message!!.startsWith("Layer missing not found"), error.message)
    }

    @Test
    fun `weights are selected by purpose group from a csv with byte order mark`() {
        val service = service("groups.yaml")

        val homes = List(10) { service.newLocation(LegacyActivityType.HOME, zone1) }
        val school = service.newLocation(LegacyActivityType.EDUCATION_PRIMARY, zone2)

        assertTrue(homes.all { it.position.x in 8.40..8.405 }) // OTHER: residential 11100
        assertTrue(school.position.x in 8.41..8.42) // EDUCATION: industrial 12100
    }

    @Test
    fun `weights without rows for the purpose are rejected`() {
        // WORK uses the global weights with its own name, which has no rows in the file
        val error = assertFails { service("groups-with-work.yaml") }
        assertTrue(error.message!!.contains("no land-use weights for activityType = WORK"), error.message)
    }

    @Test
    fun `opportunities by attractivity get log-normal or uniform sizes that sum up to the zone attractivity`() {
        val opportunities = LocationIndex.of<ActivityType>(service("attractivity.yaml").generateOpportunities())

        // WORK: zone attractivity / averageSize 100 locations of different size
        val work1 = opportunities.opportunities(LegacyActivityType.WORK, zone1.zoneId).map { it.attractivity }
        val work2 = opportunities.opportunities(LegacyActivityType.WORK, zone2.zoneId).map { it.attractivity }
        assertEquals(10, work1.size)
        assertEquals(1000.0, work1.sum(), 1e-9)
        assertEquals(work1.size, work1.toSet().size, "the locations have different sizes: $work1")
        assertEquals(3, work2.size)
        assertEquals(250.0, work2.sum(), 1e-9)

        // SHOPPING: all locations of a zone have the same size, no locations without attractivity
        val shopping = opportunities.opportunities(LegacyActivityType.SHOPPING)
        assertEquals(List(3) { 100.0 }, shopping.map { it.attractivity })
        assertEquals(setOf(zone1.zoneId), opportunities.zonesWith(LegacyActivityType.SHOPPING))
    }

    @Test
    fun `log-normal sizes are reproducible`() {
        fun sizes(): List<Double> {
            zoneRandoms.clear()
            return service("attractivity.yaml").generateOpportunities()
                .filter { it.purpose == LegacyActivityType.WORK }
                .map { it.attractivity }
        }

        assertEquals(sizes(), sizes())
    }

    @Test
    fun `service can be used as household location strategy`() {
        val strategy = PurposeLocations<TestAttributes, ActivityType, String>(service(), LegacyActivityType.HOME)

        val pairs = strategy.generateLocations(zone1, listOf("a", "b"))

        assertEquals(listOf("a", "b"), pairs.map { it.first })
        assertTrue(pairs.all { it.second.zoneId == zone1.zoneId })
    }

    @Test
    fun `repeated requests of one purpose do not change the locations of another purpose`() {
        fun workLocations(homeRequests: Int): List<Coordinate> {
            zoneRandoms.clear()
            val service = service()
            service.newLocation(LegacyActivityType.WORK, zone1) // WORK is requested first in both runs
            repeat(homeRequests) { service.newLocation(LegacyActivityType.HOME, zone1) }
            return List(5) { service.newLocation(LegacyActivityType.WORK, zone1).position.coordinate }
        }

        assertEquals(workLocations(homeRequests = 1), workLocations(homeRequests = 10))
    }

    @Test
    fun `purposes without configuration are rejected`() {
        assertFails { service().newLocation(LegacyActivityType.LEISURE, zone1) }
    }

    @Test
    fun `invalid configs are rejected before reading any input`() {
        val config = LocationGenerationConfig(
            GlobalLocationConfig(srid = 25832, zones = ZoneSource(Path("missing.geojson"), idProperty = "NO")),
            HomeLocationConfig(location = RandomInLandUse),
        )

        assertFails {
            config.createLocationService(
                listOf(zone1),
                LegacyActivityType::valueOf,
                repository,
                ::zoneRandom,
            )
        }
    }

    @Test
    fun `zones and road network from a visum net file`() {
        val zones = netZones().entries.take(3).map { (id, polygon) -> TestZone(id, polygon.centroid) }
        val service = service("net.yaml", zones)

        val homes = zones.map { service.newLocation(LegacyActivityType.HOME, it) }

        assertTrue(homes.all { it.attributes.roadAccess != RoadAccess.INVALID })
        assertTrue(homes.all { home -> zones.any { it.zoneId == home.zoneId } })
    }

    @Test
    fun `land use from the territories of a visum net file`() {
        val zonePolygons = netZones()
        val zones = zonePolygons.map { (id, polygon) -> TestZone(id, polygon.centroid) }
        // territory 1 of the net file has the land-use code 11100
        val territory = PolyZoneBuilder(netParser, VisumLocale.PolyZoneLocale("Gebiete", "\$TERRITORY:NO", "SURFACEID"))
            .makePolyZones().single { it.id.rawValue == 1 }
            .let { wgs.createMultiPolygon(it.area.toTypedArray()) }
        val service = service("territories.yaml", zones)

        // zones with a substantial part of land use 11100 get their homes there
        val zonesWith11100 = zones.filter {
            val zone = zonePolygons.getValue(it.zoneId.value.toInt())
            zone.intersection(territory).area > zone.area / 10
        }
        assertTrue(zonesWith11100.isNotEmpty())
        val homes = zonesWith11100.flatMap { service.newLocations(LegacyActivityType.HOME, it, 5) }
        assertTrue(homes.all { territory.buffer(1e-6).contains(it.position) })
    }

    private val netParser by lazy {
        NetfileParser(
            file = Path("src/test/resources/synthesis/leopoldshafen.net"),
            locale = VisumLocale().apply { connector { travelTimeCar = "T0_TSYS(P)" } },
            utmZone = 32,
            utmHemisphere = Hemisphere.NORTHERN,
        )
    }

    /** Polygons (WGS84) of the zones of the net file that have one, by zone number. */
    private fun netZones(): Map<Int, Geometry> = netParser.readPolyZones().filter { it.area.isNotEmpty() }
        .associate { it.id.rawValue to wgs.createMultiPolygon(it.area.toTypedArray()) }

    private companion object {
        const val RESOURCES = "src/test/resources/locationgeneration/factory"
    }
}
