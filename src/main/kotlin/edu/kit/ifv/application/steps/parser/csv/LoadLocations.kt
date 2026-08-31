package edu.kit.ifv.application.steps.parser.csv

import edu.kit.ifv.application.steps.HasLocationRepo
import edu.kit.ifv.application.steps.HasZoneRepo
import edu.kit.ifv.application.steps.HouseholdCodesConfig
import edu.kit.ifv.application.steps.SourceFilesConfig
import edu.kit.ifv.application.steps.UnitConfig
import edu.kit.ifv.core.modelsteps.Context
import edu.kit.ifv.core.modelsteps.resources.BinaryCacheConfig
import edu.kit.ifv.core.modelsteps.resources.CsvResource
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.core.modelsteps.resources.Resource
import edu.kit.ifv.core.modelsteps.resources.cachedCsv
import edu.kit.ifv.core.modelsteps.scopes.addResourceStep
import edu.kit.ifv.core.modelsteps.scopes.filterIdsStep
import edu.kit.ifv.core.modelsteps.scopes.mutableRepositoryScope
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.household.MutableHousehold
import edu.kit.ifv.domain.simulation.parser.LocationColumns
import edu.kit.ifv.domain.simulation.parser.LocationCsvConfig
import edu.kit.ifv.domain.simulation.parser.binary.BinaryHouseholdReader
import edu.kit.ifv.domain.simulation.parser.binary.BinaryHouseholdWriter
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationReader
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationWriter
import edu.kit.ifv.domain.simulation.parser.createLocationCsvParser
import edu.kit.ifv.utils.csv.CsvParser
import java.nio.file.Path

fun <C> C.locations(
    sealed: Boolean = false,
    scope: context(MutableRepository<StandardLocation, LocationId>) C.() -> Unit,
) where C : HasLocationRepo<StandardLocation, StandardLocation> = mutableRepositoryScope(
    getter = { mutableLocationRepository },
    sealed = sealed,
    scope = scope,
)

/**
 * Loads households from a resource.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [Context].
 * @param repository The mutable repository of households to populate. Provided via context.
 * @param resource The resource (e.g., CSV) to load households from.
 */
context(repository: MutableRepository<StandardLocation, LocationId>)
fun <C : Context> C.loadLocations(resource: Resource<StandardLocation>) =
    addResourceStep<C, StandardLocation, LocationId>(
        name = "load locations from ${resource.name}",
        resource = resource,
    )

/**
 * Creates a CSV resource for households.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasZoneRepo] for [Zone].
 * @param CFG The configuration type. Must implement [SourceFilesConfig], [UnitConfig],
 *            and [HouseholdCodesConfig].
 * @param config The configuration. Provided via context.
 * @param parser The CSV parser for households. Defaults to [householdCsvParser].
 * @param path The path to the household CSV file. Defaults to [config.sourceFiles.householdCSV].
 * @param delimiter The CSV delimiter. Defaults to [config.sourceFiles.defaultCsvDelimiter].
 * @param binaryCache Optional configuration for binary caching. Defaults to [binaryHouseholdFormat].
 * @return A [Resource] representing the household CSV.
 */
context(config: CFG)
fun <C, CFG> C.locationCsv(
    parser: CsvParser<StandardLocation> = locationCsvParser(),
    path: Path = config.sourceFiles.locationCSV,
    delimiter: String = config.sourceFiles.defaultCsvDelimiter,
    binaryCache: BinaryCacheConfig<StandardLocation>? = binaryLocationFormat(),
): Resource<StandardLocation>
        where C : HasZoneRepo<*, Zone<HasRegionType>>,
              C : HasLocationRepo<StandardLocation, StandardLocation>,
              CFG : SourceFilesConfig =
    CsvResource(
        path,
        parser,
        delimiter,
    ).let { csv ->
        binaryCache?.let {
            csv.cachedCsv(it)
        } ?: csv
    }

/**
 * Creates a binary cache configuration for locations.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasZoneRepo] for [Zone].
 * @param CFG The configuration type. Must implement [SourceFilesConfig].
 * @param config The configuration. Provided via context.
 * @return A [BinaryCacheConfig] instance.
 */
context(config: CFG)
fun <C, CFG> C.binaryLocationFormat(): BinaryCacheConfig<StandardLocation>
        where C : HasZoneRepo<*, Zone<HasRegionType>>, CFG : SourceFilesConfig =
    BinaryCacheConfig(
        cacheRootPath = config.cachePath,
        binaryReader = BinaryLocationReader(
            zoneConverter = ::getZone,
        ),
        binaryWriter = BinaryLocationWriter(),
    )


context(config: CFG)
fun <C, CFG> C.locationCsvParser(
    customizeCsvConfig: LocationCsvConfig.() -> Unit = {},
): CsvParser<StandardLocation>
        where C : HasZoneRepo<*, Zone<HasRegionType>>,
              CFG : SourceFilesConfig =
    createLocationCsvParser(
        LocationCsvConfig(
            columns = LocationColumns(),
            getZone = ::getZone,
            roadPositionParser = PointAndRoadPositionParser.parseWGS,
            filter = { true },
            errorHandling = config.errorHandling,
        ).also {
            it.customizeCsvConfig()
        }
    )

/**
 * Filters locations by a list of valid IDs.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [Context].
 * @param repository The mutable repository of locations to filter. Provided via context.
 * @param valid The collection of location IDs to keep.
 */
context(repository: MutableRepository<StandardLocation, LocationId>)
fun <C : Context> C.filterLocations(valid: Collection<LocationId>) =
    filterIdsStep("filter households by list of valid ids") {
        it in valid
    }

