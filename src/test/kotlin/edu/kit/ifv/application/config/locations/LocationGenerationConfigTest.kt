package edu.kit.ifv.application.config.locations

import com.fasterxml.jackson.module.kotlin.readValue
import edu.kit.ifv.application.config.Yaml
import edu.kit.ifv.domain.shared.location.road.ZoneLinkSelection
import edu.kit.ifv.domain.shared.location.road.ZoneRoadPosition
import edu.kit.ifv.units.meters
import kotlin.io.path.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LocationGenerationConfigTest {

    private fun parse(yaml: String): LocationGenerationConfig = Yaml.mapper.readValue(yaml)

    private val example = LocationGenerationConfig.read(Path("src/main/resources/location-generation-example.yaml"))

    @Test
    fun `example config is parsed and valid`() {
        assertEquals(25832, example.global.srid)
        assertEquals(Path("data/network.net"), example.global.zones.file)
        assertEquals(Path("data/network.net"), example.global.networkFile)
        assertEquals(10.0, example.global.maxLateralDistance)
        assertEquals(true, example.global.keepDrawnBuildings)
        assertEquals(
            listOf(
                "HOME",
                "WORK",
                "BUSINESS",
                "SHOPPING",
                "SERVICE",
                "LEISURE",
                "PRIVATE_BUSINESS",
                "EDUCATION_PRIMARY",
            ),
            example.purposes.keys.toList(),
        )
        assertEquals(emptyList(), example.validate())
    }

    @Test
    fun `road access matching is parsed`() {
        val matching = assertIs<NearestLinkInZone>(example.global.network!!.roadAccess)

        assertEquals(ZoneLinkSelection.MinLengthInZone(50.meters), matching.zoneLinkSelection())
        assertEquals(ZoneRoadPosition.WITHIN_ZONE, matching.roadPosition)
    }

    @Test
    fun `unknown keys are rejected`() {
        assertFails {
            parse(
                """
                global:
                  srid: 25832
                  zones: network.net
                  network:
                    road_access:
                      by: NEAREST_MIDPOINT
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `layers are only allowed for GeoPackage and Visum net files`() {
        val config = parse(
            """
            global:
              srid: 25832
              zones: {file: zones.gpkg, layer: zones, idProperty: NO}
              landUse: {file: landuse.geojson, layer: landuse, typeProperty: code}
              buildings: {file: buildings.shp, typeProperty: building}
            homeLocations:
              location: {by: BUILDINGS}
              landUseWeights: {weights: {"1": 1.0}}
            """.trimIndent(),
        )

        assertEquals("zones", config.global.zones.layer)
        assertEquals(
            listOf(
                "global.landUse: layer landuse is specified, but given file is neither GeoPackage nor Visum net " +
                    "file: landuse.geojson",
                "global.buildings: unsupported file buildings.shp, use GeoJSON, GeoPackage or a Visum net file",
            ),
            config.validate(),
        )
    }

    @Test
    fun `purposes can use their own land use`() {
        assertEquals(
            TypedGeometrySource(Path("data/landuse_home.geojson"), "code"),
            example.homeLocations!!.landUse,
        )
        assertEquals(null, example.opportunities.getValue("WORK").landUse)
    }

    @Test
    fun `keep drawn buildings is set globally per building type`() {
        assertEquals(false, example.global.keepDrawnBuildings("house"))
        assertEquals(false, example.global.keepDrawnBuildings("detached"))
        assertEquals(true, example.global.keepDrawnBuildings("apartments"))
    }

    @Test
    fun `purposes select building types from a comma separated list`() {
        val home = assertIs<BuildingsByType>(example.homeLocations!!.location)
        val leisure = assertIs<BuildingsByType>(example.opportunities.getValue("LEISURE").location)

        assertEquals(setOf("house", "detached", "apartments", "residential"), home.types)
        assertTrue(home.selects("house"))
        assertTrue(!home.selects("retail"))
        assertEquals(setOf("retail", "commercial", "sports_hall"), leisure.types)
        assertEquals(null, BuildingsByType().types)
        assertTrue(BuildingsByType().selects("anything"))
    }

    @Test
    fun `untyped buildings can override the global keep setting`() {
        val work = assertIs<Buildings>(example.opportunities.getValue("WORK").location)
        val business = assertIs<Buildings>(example.opportunities.getValue("BUSINESS").location)
        assertEquals(true, work.keep(globalDefault = true))
        assertEquals(false, business.keep(globalDefault = true))
    }

    @Test
    fun `nearest road access as boolean or object`() {
        val opportunities = example.opportunities

        assertEquals(RoadAccessConfig(), example.homeLocations!!.nearestRoadAccess)
        assertEquals(RoadAccessConfig.DISABLED, opportunities.getValue("BUSINESS").nearestRoadAccess)
        assertEquals(RoadAccessConfig.DISABLED, opportunities.getValue("LEISURE").nearestRoadAccess)
        assertEquals(RoadAccessConfig(snapToRoad = true), opportunities.getValue("SHOPPING").nearestRoadAccess)
        assertEquals(
            RoadAccessConfig(snapToRoad = true, addLateralDistance = true),
            opportunities.getValue("SERVICE").nearestRoadAccess,
        )
    }

    @Test
    fun `lateral distance requires snapping to the road`() {
        val config = sameAsConfig(
            """
            WORK:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
              nearestRoadAccess: {addLateralDistance: true}
            """,
        )

        assertTrue("WORK.nearestRoadAccess: addLateralDistance requires snapToRoad" in config.validate())
    }

    @Test
    fun `land use weights from file with or without purpose column, or inline`() {
        val opportunities = example.opportunities

        assertEquals(
            LandUseWeightsConfig(file = Path("data/opportunity_weights_landuse.csv"), purposeColumn = "activityType"),
            example.global.landUseWeights,
        )
        assertEquals(
            LandUseWeightsConfig(file = Path("data/work_landuse_weights.csv")),
            opportunities.getValue("WORK").landUseWeights,
        )
        assertEquals(
            LandUseWeightsConfig(
                file = Path("data/project_landuse_weights.csv"),
                purposeColumn = "purpose",
                typeColumn = "clc_code",
            ),
            opportunities.getValue("SERVICE").landUseWeights,
        )
        assertEquals(
            LandUseWeightsConfig(weights = mapOf("12100" to 1.0, "11100" to 0.2)),
            opportunities.getValue("SHOPPING").landUseWeights,
        )
        assertEquals(null, opportunities.getValue("BUSINESS").landUseWeights)
    }

    @Test
    fun `land use weights need either a file or weights`() {
        val config = sameAsConfig(
            """
            WORK:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
              landUseWeights: {file: w.csv, weights: {"1": 1.0}}
            SHOPPING:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
              landUseWeights: {weights: {"1": 1.0}, purposeColumn: activityType, label: SHOP}
            """,
        )

        assertEquals(
            listOf(
                "WORK.landUseWeights: needs either a file or weights",
                "SHOPPING.landUseWeights: purposeColumn is only used with a file",
            ),
            config.validate(),
        )
    }

    @Test
    fun `numbers of locations are parsed`() {
        val opportunities = example.opportunities

        assertEquals(FromUniformAttractivity(50.0), opportunities.getValue("WORK").numberOfLocations)
        assertEquals(FromScaledLogNormalAttractivity(200.0, 0.5), opportunities.getValue("BUSINESS").numberOfLocations)
        // default standard deviation
        assertEquals(FromScaledLogNormalAttractivity(20.0, 0.25), opportunities.getValue("LEISURE").numberOfLocations)
        assertEquals(ConstantPerZone(2), opportunities.getValue("SHOPPING").numberOfLocations)
        assertIs<FromCsv>(opportunities.getValue("EDUCATION_PRIMARY").numberOfLocations)
        assertEquals(AroundCentroid(100.0), opportunities.getValue("EDUCATION_PRIMARY").location)
    }

    private fun attractivityConfig(numberOfLocations: String, attractivity: Boolean = true) = parse(
        """
        global:
          srid: 25832
          zones: {file: zones.geojson, idProperty: NO}
          ${if (attractivity) "attractivity: attractivities.csv" else ""}
        opportunities:
          WORK:
            numberOfLocations: $numberOfLocations
            location: {by: AROUND_CENTROID}
        """.trimIndent(),
    )

    @Test
    fun `attractivity based numbers of locations are parsed, ATTRACTIVITY is the old name of ATTRACTIVITY_UNIFORM`() {
        fun numberOfLocations(yaml: String) = attractivityConfig(yaml).opportunities.getValue("WORK").numberOfLocations

        assertEquals(FromUniformAttractivity(1.0), numberOfLocations("{by: ATTRACTIVITY_UNIFORM}"))
        assertEquals(FromUniformAttractivity(30.0), numberOfLocations("{by: ATTRACTIVITY, averageSize: 30}"))
        assertEquals(
            FromScaledLogNormalAttractivity(1.0, 0.25),
            numberOfLocations("{by: ATTRACTIVITY_SCALED_LOGNORMAL}"),
        )
        assertEquals(
            FromScaledLogNormalAttractivity(30.0, 0.0),
            numberOfLocations("{by: ATTRACTIVITY_SCALED_LOGNORMAL, averageSize: 30, stdDeviation: 0}"),
        )
        assertEquals(emptyList(), attractivityConfig("{by: ATTRACTIVITY_SCALED_LOGNORMAL}").validate())
    }

    @Test
    fun `the standard deviation is only allowed for the log-normal sizes`() {
        assertFails { attractivityConfig("{by: ATTRACTIVITY_UNIFORM, stdDeviation: 0.5}") }
    }

    @Test
    fun `attractivity based numbers of locations require attractivities and valid parameters`() {
        assertEquals(
            listOf("WORK: numberOfLocations by ATTRACTIVITY_* requires global.attractivity"),
            attractivityConfig("{by: ATTRACTIVITY_SCALED_LOGNORMAL}", attractivity = false).validate(),
        )
        assertEquals(
            listOf("WORK: numberOfLocations.averageSize must be positive"),
            attractivityConfig("{by: ATTRACTIVITY_UNIFORM, averageSize: 0}").validate(),
        )
        assertEquals(
            listOf(
                "WORK: numberOfLocations.averageSize must be positive",
                "WORK: numberOfLocations.stdDeviation must not be negative",
            ),
            attractivityConfig("{by: ATTRACTIVITY_SCALED_LOGNORMAL, averageSize: -1, stdDeviation: -0.1}").validate(),
        )
    }

    @Test
    fun `defaults are applied`() {
        val config = parse(
            """
            global:
              srid: 25832
              zones:
                file: zones.geojson
                idProperty: NO
            homeLocations:
              location:
                by: AROUND_CENTROID
            """.trimIndent(),
        )

        assertEquals(10.0, config.global.maxLateralDistance)
        assertEquals(true, config.global.keepDrawnBuildings)
        assertEquals("HOME", config.homeLocations!!.purpose)
        assertEquals(AroundCentroid(100.0), config.homeLocations!!.location)
        assertEquals(RoadAccessConfig.DISABLED, config.homeLocations!!.nearestRoadAccess)
        assertEquals(null, config.global.networkFile)
        assertEquals(emptyList(), config.validate())
    }

    @Test
    fun `missing inputs are reported`() {
        val config = parse(
            """
            global:
              srid: 25832
              zones:
                file: zones.geojson
                idProperty: NO
            opportunities:
              WORK:
                numberOfLocations:
                  by: ATTRACTIVITY
                location:
                  by: BUILDINGS
                nearestRoadAccess: true
            """.trimIndent(),
        )

        val problems = config.validate()

        assertEquals(5, problems.size, problems.joinToString("\n"))
        assertTrue(problems.all { it.startsWith("WORK: ") })
    }

    private fun sameAsConfig(opportunities: String) = parse(
        """
        global:
          srid: 25832
          zones: {file: zones.geojson, idProperty: NO}
        homeLocations:
          location: {by: AROUND_CENTROID}
        opportunities:
        """.trimIndent() + "\n" + opportunities.trimIndent().prependIndent("  "),
    )

    @Test
    fun `sameAs references a purpose defined before`() {
        val config = sameAsConfig(
            """
            WORK:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
            BUSINESS:
              numberOfLocations: {by: CONSTANT, perZone: 2}
              sameAs: WORK
            VISIT:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              sameAs: HOME
            """,
        )

        assertEquals("WORK", config.opportunities.getValue("BUSINESS").sameAs)
        assertEquals(null, config.opportunities.getValue("BUSINESS").location)
        assertEquals(emptyList(), config.validate())
    }

    @Test
    fun `sameAs to unknown, later or own purposes is reported`() {
        val config = sameAsConfig(
            """
            WORK:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              sameAs: BUSINESS
            BUSINESS:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              sameAs: BUSINESS
            SHOPPING:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              sameAs: UNKNOWN
            """,
        )

        val problems = config.validate()

        assertEquals(3, problems.size, problems.joinToString("\n"))
        assertTrue(problems.any { it.startsWith("WORK: sameAs references BUSINESS, which is not defined before") })
        assertTrue(problems.any { it.startsWith("BUSINESS: sameAs references BUSINESS, which is not defined before") })
        assertTrue(problems.any { it.startsWith("SHOPPING: sameAs references the undefined purpose") })
    }

    @Test
    fun `sameAs excludes own location settings`() {
        val config = sameAsConfig(
            """
            WORK:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
            SHOPPING:
              numberOfLocations: {by: CONSTANT, perZone: 1}
            BUSINESS:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
              sameAs: WORK
            SERVICE:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              landUse: {file: landuse.geojson, typeProperty: code}
              sameAs: WORK
            """,
        )

        val problems = config.validate()

        assertTrue("SHOPPING: needs either location or sameAs" in problems, problems.joinToString("\n"))
        assertTrue("BUSINESS: needs either location or sameAs" in problems, problems.joinToString("\n"))
        assertTrue(problems.any { it.startsWith("SERVICE: sameAs takes nearestRoadAccess") })
    }

    @Test
    fun `opportunities must not use the home purpose`() {
        val config = sameAsConfig(
            """
            HOME:
              numberOfLocations: {by: CONSTANT, perZone: 1}
              location: {by: AROUND_CENTROID}
            """,
        )

        assertEquals(
            listOf("HOME: opportunities must not use the home purpose HOME (homeLocations.purpose)"),
            config.validate(),
        )
    }

    @Test
    fun `config of the synthesis example is parsed and valid`() {
        val config = LocationGenerationConfig.read(
            Path("src/test/resources/synthesis/leopoldshafen-location-generation.yaml"),
        )

        assertEquals(setOf("HOME", "WORK", "EDUCATION_PRIMARY", "EDUCATION_SECONDARY"), config.purposes.keys)
        assertTrue(config.global.zones.isVisumNet)
        assertEquals("CODE_LC", config.global.landUse!!.typeProperty)
        assertEquals("EDUCATION", config.opportunities.getValue("EDUCATION_PRIMARY").landUseWeights!!.label)
        assertEquals("EDUCATION_PRIMARY", config.opportunities.getValue("EDUCATION_SECONDARY").sameAs)
        assertEquals(emptyList(), config.validate())
    }

    @Test
    fun `compressed Visum net files are net files`() {
        assertTrue(Path("data/rastatt.net").isVisumNet())
        assertTrue(Path("data/rastatt.NET.bz2").isVisumNet())
        assertTrue(Path("data/rastatt.net.gz").isVisumNet())
        assertFalse(Path("data/rastatt.bz2").isVisumNet())
        assertFalse(Path("data/zones.geojson.gz").isVisumNet())
        val config = GlobalLocationConfig(
            srid = 25832,
            zones = ZoneSource(Path("rastatt.net.bz2")),
            network = NetworkConfig(),
        )
        assertEquals(Path("rastatt.net.bz2"), config.networkFile)
    }
}
