package edu.kit.ifv.application.config.locations

import com.fasterxml.jackson.annotation.JsonCreator
import edu.kit.ifv.Srid
import edu.kit.ifv.application.config.Yaml
import edu.kit.ifv.isVisumNetFile
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.extension

/**
 * All settings of the long-term location generation in one YAML file, see `location-generation-example.yaml`.
 *
 * @property global input data and settings shared by all purposes.
 * @property homeLocations how households get their home location (generated per household during synthesis).
 * @property opportunities locations generated in advance per purpose (activity type name), e.g. WORK.
 */
data class LocationGenerationConfig(
    val global: GlobalLocationConfig,
    val homeLocations: HomeLocationConfig? = null,
    val opportunities: Map<String, OpportunityConfig> = emptyMap(),
) {
    /** All purposes with their location settings, home first. */
    val purposes: Map<String, PurposeLocationConfig>
        get() = listOfNotNull(homeLocations?.let { it.purpose to it }).toMap() + opportunities

    /** Errors that prevent building the configured generators, e.g. missing input files; empty if valid. */
    fun validate(): List<String> = collectConfigErrors()

    companion object {
        fun read(path: Path): LocationGenerationConfig = Yaml.readYaml(path)
    }
}

/**
 * Glocal location config data class.
 *
 * @property srid metric CRS (EPSG code) of all geometric calculations, see [Srid].
 * @property zones zone polygons.
 * @property visumLocale column names of Visum net files that differ from the defaults of mobiToppIO's `VisumLocale`,
 * per table (`connector`, `node`, `link`, `zone`, `polyZone`), e.g. `connector: {travelTimeCar: "T0_TSYS(P)"}`.
 * @property landUse land-use polygons with their type, required by all algorithms except [AroundCentroid];
 * purposes can use their own land use instead.
 * @property landUseWeights land-use weights of all purposes, usually a CSV with a purpose column; purposes can
 * override it.
 * @property network road network; required if any purpose uses `nearestRoadAccess`.
 * @property buildings building footprints with their type; default for the building algorithms.
 * @property keepDrawnBuildings whether a building can receive any number of locations (`true`) or at most one
 * (`false`); default for all building types not listed in [keepDrawnBuildingsByType].
 * @property keepDrawnBuildingsByType [keepDrawnBuildings] per building type, the same for all purposes.
 * @property maxLateralDistance maximum random distance in m between road and location for `addLateralDistance`.
 * @property attractivity zone attractivities.
 * required by [FromUniformAttractivity] and [FromScaledLogNormalAttractivity].
 */
data class GlobalLocationConfig(
    val srid: Int,
    val zones: ZoneSource,
    val visumLocale: Map<String, Map<String, String>> = emptyMap(),
    val landUse: TypedGeometrySource? = null,
    val landUseWeights: LandUseWeightsConfig? = null,
    val network: NetworkConfig? = null,
    val buildings: TypedGeometrySource? = null,
    val keepDrawnBuildings: Boolean = true,
    val keepDrawnBuildingsByType: Map<String, Boolean> = emptyMap(),
    val maxLateralDistance: Double = DEFAULT_MAX_LATERAL_DISTANCE,
    val attractivity: Path? = null,
) {
    /** Whether buildings of [type] keep receiving locations after they were drawn. */
    fun keepDrawnBuildings(type: String): Boolean = keepDrawnBuildingsByType[type] ?: keepDrawnBuildings

    /** The network file; defaults to the zone file if that is a Visum net file. */
    val networkFile: Path?
        get() = network?.file ?: zones.file.takeIf { network != null && it.isVisumNet() }

    private companion object {
        const val DEFAULT_MAX_LATERAL_DISTANCE = 10.0
    }
}

/** Whether this is a Visum net file, also compressed (e.g. `rastatt.net.bz2`), see mobiToppIO's [isVisumNetFile]. */
internal fun Path.isVisumNet(): Boolean = isVisumNetFile()

/**
 * Zone polygons: a Visum net file (zones matched by visum id) or a GeoJSON/GeoPackage with the zone id in
 * [idProperty]. In YAML either the file only (`zones: net.net`) or an object.
 *
 * @property layer table of a GeoPackage file; the first table if not set. Not allowed for other files.
 * @property srid CRS of the file if its geometries carry none (GeoJSON is WGS84 by definition); for Visum net
 * files the CRS of their coordinates.
 */
data class ZoneSource(
    val file: Path,
    val idProperty: String? = null,
    val srid: Int = Srid.WGS84.code,
    val layer: String? = null,
) {
    val isVisumNet: Boolean get() = file.isVisumNet()

    companion object {
        @JvmStatic
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        fun fromFile(file: String) = ZoneSource(Path(file))
    }
}

/**
 * Polygons with a type, e.g. land use or building footprints, from GeoJSON, GeoPackage or a Visum net file. A Visum
 * net file provides its territories (table `Gebiete`, `$TERRITORY`), e.g. land use with its code in `CODE_LC`.
 *
 * @property typeProperty property holding the type (e.g. a land-use code or the OSM `building` tag); for Visum net
 * files a column of the territory table.
 * @property layer table of a GeoPackage file, the first table if not set; for Visum net files the name of the
 * territory table (as in `* Tabelle: Gebiete`), `Gebiete` if not set. Not allowed for other files.
 * @property srid CRS of the file if its geometries carry none (GeoJSON is WGS84 by definition); for Visum net files
 * the CRS of their coordinates.
 */
data class TypedGeometrySource(
    val file: Path,
    val typeProperty: String,
    val srid: Int = Srid.WGS84.code,
    val layer: String? = null,
)

/**
 * A GeoJSON or GeoPackage file with polygons and one property per polygon, e.g. a zone id or a land-use type.
 *
 * @property srid CRS of the polygons if the file does not define one (GeoJSON files; GeoPackage tables without SRID).
 */
data class GeometryFile(val file: Path, val property: String, val srid: Int, val layer: String?) {
    constructor(source: ZoneSource) : this(source.file, source.idProperty.orEmpty(), source.srid, source.layer)
    constructor(source: TypedGeometrySource) : this(source.file, source.typeProperty, source.srid, source.layer)

    val isGeoPackage: Boolean get() = file.extension.lowercase() == GEO_PACKAGE
    val isVisumNet: Boolean get() = file.isVisumNet()

    internal companion object {
        val GEO_JSON = setOf("geojson", "json")
        const val GEO_PACKAGE = "gpkg"
    }
}
