package edu.kit.ifv.application.config.locations

import edu.kit.ifv.LandUseModel
import edu.kit.ifv.LandUseParser
import edu.kit.ifv.LandUseZone
import edu.kit.ifv.NetfileParser
import edu.kit.ifv.Srid
import edu.kit.ifv.UtmZone
import edu.kit.ifv.VISUM_TERRITORIES
import edu.kit.ifv.VisumLocale
import edu.kit.ifv.VisumZoneId
import edu.kit.ifv.application.config.Yaml
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.domain.shared.behavior.AttractivenessFromCsv
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.LocatableGraph
import edu.kit.ifv.domain.shared.location.road.MidpointLocatableGraph
import edu.kit.ifv.domain.shared.location.road.NearestLinkLocatableGraph
import edu.kit.ifv.domain.shared.location.road.ZonedLocatableGraph
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasVisumId
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.CentroidLocationGenerator
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.DefaultLocationService
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.LandUseLocationGenerator
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.LocationGenerator
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.LocationService
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.NumberOfLocationsModel
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.LandUseIndex
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.PurposeWeights
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.ZoneGeometryProvider
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.Building
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.BuildingPlacement
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.BuildingPlacementByType
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.PlacementStrategy
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.UniformPointInArea
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess.RoadConnection
import edu.kit.ifv.geometry
import edu.kit.ifv.geopackage.GeoPackageAdapter
import edu.kit.ifv.readPolyZones
import edu.kit.ifv.readTerritories
import edu.kit.ifv.units.meters
import edu.kit.ifv.utils.csv.DefaultCsvReader
import org.locationtech.jts.geom.Geometry
import java.nio.file.Path
import kotlin.random.Random

/**
 * Creates the [LocationService] configured by this config for [zones].
 *
 * Input files are read on first use, each only once, and only if a purpose needs them.
 *
 * @param zones the zones to generate locations in. With zone polygons from a Visum net file zones are matched by
 * their visum id ([HasVisumId]) or, without one, by their zone id; otherwise the zone id is matched with the id
 * property of the zone file.
 * @param purposeOf decodes the purpose names of the config, e.g. `LegacyActivityType::valueOf`.
 * @param repository location repository the opportunities are added to.
 * @param zoneRandom random generator of a zone, the same one on every call, e.g. `randomProvider::provideFor` of the
 * synthesis; see [DefaultLocationService].
 */
fun <Z : HasRegionType> LocationGenerationConfig.createLocationService(
    zones: Collection<Zone<Z>>,
    purposeOf: (String) -> ActivityType,
    repository: MutableRepository<StandardLocation, LocationId>,
    zoneRandom: (Zone<Z>) -> Random,
): LocationService<Zone<Z>, ActivityType> {
    val errors = validate()
    require(errors.isEmpty()) {
        "Invalid location generation config:\n${errors.joinToString("\n")}"
    }

    return LocationServiceBuilder(this, zones, purposeOf).build(repository, zoneRandom)
}

@Suppress("TooManyFunctions")
private class LocationServiceBuilder<Z : HasRegionType>(
    private val config: LocationGenerationConfig,
    private val zones: Collection<Zone<Z>>,
    private val purposeOf: (String) -> ActivityType,
) {
    private val global = config.global
    private val srid = global.srid

    fun build(
        repository: MutableRepository<StandardLocation, LocationId>,
        zoneRandom: (Zone<Z>) -> Random,
    ): LocationService<Zone<Z>, ActivityType> {
        // purposes are in definition order, so a sameAs reference is always built before
        val generators = mutableMapOf<ActivityType, LocationGenerator<Zone<Z>, ActivityType>>()
        config.purposes.forEach { (name, purposeConfig) ->
            val sameAs = (purposeConfig as? OpportunityConfig)?.sameAs
            generators[purposeOf(name)] = if (sameAs != null) {
                generators.getValue(purposeOf(sameAs))
            } else {
                generatorFor(name, purposeConfig)
            }
        }
        val opportunities = config.opportunities.entries.associate { (name, opportunity) ->
            purposeOf(name) to numberOfLocations(opportunity.numberOfLocations, zoneRandom)
        }
        return DefaultLocationService(
            zones,
            generators,
            opportunities,
            repository,
            zoneRandom,
            homePurpose = config.homeLocations?.let { purposeOf(it.purpose) },
        )
    }

    private fun generatorFor(name: String, purpose: PurposeLocationConfig): LocationGenerator<Zone<Z>, ActivityType> {
        val roadConnection = roadConnection(purpose.nearestRoadAccess)
        return when (val location = requireNotNull(purpose.location)) {
            is AroundCentroid -> CentroidLocationGenerator(
                location.radius.meters,
                srid,
                roadConnection,
            )

            else -> LandUseLocationGenerator<Z, ActivityType, String>(
                landUseIndex(requireNotNull(purpose.landUse ?: global.landUse) { "$name: no landUse" }),
                weights(name, purpose),
                zoneGeometry,
                srid,
                placement(location),
                roadConnection,
            )
        }
    }

    private fun placement(location: LocationAlgorithm): PlacementStrategy = when (location) {
        is RandomInLandUse -> UniformPointInArea

        is Buildings -> BuildingPlacement(
            buildings(location.buildings).map { it.second },
            location.keep(global.keepDrawnBuildings),
        )

        is BuildingsByType -> BuildingPlacementByType(
            buildings(location.buildings).filter { location.selects(it.first) },
            { type -> global.keepDrawnBuildings(type) },
        )

        is AroundCentroid -> error("AROUND_CENTROID does not place locations in land use")
    }

    private fun roadConnection(access: RoadAccessConfig): RoadConnection? = if (access.enabled) {
        RoadConnection(
            roads,
            snapToRoad = access.snapToRoad,
            maxLateralDistance = global.maxLateralDistance.meters.takeIf { access.addLateralDistance },
        )
    } else {
        null
    }

    private fun numberOfLocations(
        model: NumberOfLocationsModelConfig,
        zoneRandom: (Zone<Z>) -> Random,
    ): NumberOfLocationsModel<Zone<Z>, ActivityType> = when (model) {
        is ConstantPerZone -> NumberOfLocationsModel.constant(model.perZone)

        is FromUniformAttractivity -> NumberOfLocationsModel.fromUniformAttractiveness(
            attractiveness,
        ) { model.averageSize }

        is FromScaledLogNormalAttractivity -> NumberOfLocationsModel.fromLogNormalAttractiveness(
            attractiveness,
            averageSize = { model.averageSize },
            stdDev = model.stdDeviation,
            zoneRandomProvider = zoneRandom,
        )

        is FromCsv -> NumberOfLocationsModel.fromCsv(model.file, model.zoneColumn, model.countColumn)
    }

    private val landUseIndexes = mutableMapOf<TypedGeometrySource, LandUseIndex<String>>()

    /** The land-use index of [source]; each land-use file is read once and shared by all purposes using it. */
    private fun landUseIndex(source: TypedGeometrySource): LandUseIndex<String> =
        landUseIndexes.getOrPut(source) { LandUseIndex(typedGeometries(source), srid) }

    /** Land-use weights of the purpose [name]: the purpose's own weights, otherwise the global ones. */
    private fun weights(name: String, purpose: PurposeLocationConfig): PurposeWeights<ActivityType, String> {
        val source = requireNotNull(purpose.landUseWeights ?: global.landUseWeights) { "$name: no landUseWeights" }
        val weights = source.weights?.mapKeys { normalizedType(it.key) } ?: readWeights(source, name)
        return PurposeWeights { _, type -> weights[type] ?: 0.0 }
    }

    private fun readWeights(source: LandUseWeightsConfig, purpose: String): Map<String, Double> {
        val selected = source.label ?: purpose
        val weights = DefaultCsvReader(source.file!!).rows()
            .filter { row -> source.purposeColumn?.let { row(it) == selected } ?: true }
            .associate { normalizedType(it(source.typeColumn)) to it(source.weightColumn).toDouble() }
        require(weights.isNotEmpty()) {
            "$purpose: no land-use weights for ${source.purposeColumn} = $selected in ${source.file}"
        }
        return weights
    }

    private val buildingsBySource = mutableMapOf<TypedGeometrySource, List<Pair<String, Building>>>()

    /** The buildings of [source], or the global buildings; each file is read once. */
    private fun buildings(source: TypedGeometrySource?): List<Pair<String, Building>> {
        val file = requireNotNull(source ?: global.buildings) { "No buildings configured" }
        return buildingsBySource.getOrPut(file) { Building.fromFootprints(typedGeometries(file), srid) }
    }

    private val zonePolygons: Map<ZoneId, Geometry> by lazy {
        if (global.zones.isVisumNet) visumZonePolygons() else zonePolygonsFromProperty()
    }

    private val zoneGeometry = ZoneGeometryProvider<Zone<Z>> { zone ->
        requireNotNull(zonePolygons[zone.zoneId]) { "No polygon for zone ${zone.zoneId.value} in ${global.zones.file}" }
    }

    private fun visumZonePolygons(): Map<ZoneId, Geometry> {
        val polyZones = netfileParser(global.zones.file).readPolyZones().associateBy { it.id }
        return zones.mapNotNull { zone ->
            // zones without visum id are matched by their zone id (the Visum zone number)
            val visumId = (zone.attributes as? HasVisumId)?.visumId ?: zone.zoneId.value.toInt()
            val polyZone = polyZones[VisumZoneId(visumId)]?.takeIf { it.area.isNotEmpty() } ?: return@mapNotNull null
            zone.zoneId to polyZone.geometry()
        }.toMap()
    }

    /** The territories of a Visum net file with the value of the column [GeometryFile.property], e.g. `CODE_LC`. */
    private fun territories(source: GeometryFile): LandUseModel<String> =
        netfileParser(source.file, source.srid).readTerritories(source.property, source.layer ?: VISUM_TERRITORIES)

    private fun zonePolygonsFromProperty(): Map<ZoneId, Geometry> =
        polygons(GeometryFile(global.zones)).associate { ZoneId(it.type.toDouble().toLong()) to it.area }

    private val roads: LocatableGraph by lazy {
        val network = netfileParser(global.networkFile!!).parseNetwork {}
        when (val matching = global.network!!.roadAccess) {
            is NearestMidpoint -> MidpointLocatableGraph(network, srid)

            is NearestLink -> NearestLinkLocatableGraph(network, srid)

            is NearestLinkInZone -> ZonedLocatableGraph(
                network,
                zonePolygons::get,
                srid,
                matching.zoneLinkSelection(),
                matching.roadPosition,
            )
        }
    }

    private val netfileParsers = mutableMapOf<Pair<Path, Int>, NetfileParser>()

    /** The parser of the net [file] with coordinates in [inputSrid]; each file is read once per CRS. */
    private fun netfileParser(file: Path, inputSrid: Int = netSrid(file)): NetfileParser =
        netfileParsers.getOrPut(file to inputSrid) {
            NetfileParser(
                file = file,
                locale = visumLocale(),
                inputSRID = inputSrid,
                // the UTM zone of the metric CRS of the calculations (zone 32N if that is no UTM CRS)
                utmZone = UtmZone.ofOrDefault(srid),
            )
        }

    /** CRS of the coordinates in the net [file]. */
    private fun netSrid(file: Path): Int = when {
        file == global.zones.file -> global.network?.srid ?: global.zones.srid
        else -> global.network?.srid ?: Srid.WGS84.code
    }

    /** The default Visum locale with the column names of `global.visumLocale`. */
    private fun visumLocale(): VisumLocale = VisumLocale().apply {
        global.visumLocale.forEach { (table, columns) ->
            when (table) {
                "connector" -> connector = Yaml.mapper.updateValue(connector, columns)
                "node" -> node = Yaml.mapper.updateValue(node, columns)
                "link" -> link = Yaml.mapper.updateValue(link, columns)
                "zone" -> zone = Yaml.mapper.updateValue(zone, columns)
                "polyZone" -> polyZone = Yaml.mapper.updateValue(polyZone, columns)
                else -> throw IllegalArgumentException("Unknown visumLocale table $table")
            }
        }
    }

    private val attractiveness by lazy {
        val purposes = config.opportunities.filterValues { it.numberOfLocations is FromAttractivity }.keys
        AttractivenessFromCsv(path = global.attractivity!!, activityTypes = purposes.map(purposeOf).toSet())
    }

    private fun typedGeometries(source: TypedGeometrySource): LandUseModel<String> =
        LandUseModel(polygons(GeometryFile(source)).map { LandUseZone(normalizedType(it.type), it.area) })

    /** The polygons of [source] with the value of its property as text. */
    private fun polygons(source: GeometryFile): LandUseModel<String> {
        source.fileSpecificError()?.let { throw IllegalArgumentException(it) }
        return when {
            source.isGeoPackage -> geoPackage(source)
            source.isVisumNet -> territories(source)
            else -> geoJson(source)
        }
    }

    private fun geoJson(source: GeometryFile): LandUseModel<String> =
        LandUseParser(srid = source.srid, zoneTypePropertyName = source.property, typeEncoder = { it })
            .parse(source.file)

    /** Reads a GeoPackage table; geometries get the SRID of the table, or [GeometryFile.srid] if it has none. */
    private fun geoPackage(source: GeometryFile): LandUseModel<String> {
        val adapter = GeoPackageAdapter(source.file)
        val index = source.layer?.let { layer ->
            require(adapter.tableExists(layer)) {
                "Layer $layer not found in ${source.file}:\n${adapter.overview()}"
            }
            adapter.getIndexOfTable(layer)
        } ?: 0
        val table = adapter.getTableSchema(index)
        require(source.property in table.columns) {
            "Property ${source.property} not found in layer ${table.tableName} of ${source.file}: ${table.columns.keys}"
        }
        val srid = table.srid.takeIf { it != 0 } ?: source.srid
        return LandUseModel(
            adapter.read(index) { geometry, values ->
                if (geometry.srid == 0) {
                    geometry.srid = srid
                }
                LandUseZone(requireNotNull(values[source.property]).toString(), geometry)
            },
        )
    }
}

/** Land-use and building types as text: whole numbers without decimals, so `11100.0` in GeoJSON matches `11100`. */
private fun normalizedType(type: String): String {
    val trimmed = type.trim()
    val number = trimmed.toDoubleOrNull() ?: return trimmed
    return if (number % 1.0 == 0.0) number.toLong().toString() else trimmed
}
