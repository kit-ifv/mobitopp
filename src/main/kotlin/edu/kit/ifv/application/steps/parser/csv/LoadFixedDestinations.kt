package edu.kit.ifv.application.steps.parser.csv
import edu.kit.ifv.application.steps.ActivityTypesConfig
import edu.kit.ifv.application.steps.HasLocationRepo
import edu.kit.ifv.application.steps.HasPersonRepo
import edu.kit.ifv.application.steps.HasZoneRepo
import edu.kit.ifv.application.steps.SourceFilesConfig
import edu.kit.ifv.core.modelsteps.resources.BinaryCacheConfig
import edu.kit.ifv.core.modelsteps.resources.CsvResource
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.core.modelsteps.resources.Resource
import edu.kit.ifv.core.modelsteps.resources.cachedCsv
import edu.kit.ifv.core.modelsteps.scopes.updateEachStep
import edu.kit.ifv.core.modelsteps.steps.modelStep
import edu.kit.ifv.domain.shared.data.activity.ActivityId
import edu.kit.ifv.domain.shared.data.household.HouseholdId
import edu.kit.ifv.domain.shared.data.person.PersonId
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.ActivityLocation
import edu.kit.ifv.domain.simulation.data.MutablePlannedActivity
import edu.kit.ifv.domain.simulation.data.person.HasHousehold
import edu.kit.ifv.domain.simulation.data.sharing.HasStandardLocation
import edu.kit.ifv.domain.simulation.parser.FixedDestinationColumns
import edu.kit.ifv.domain.simulation.parser.FixedDestinationCsvConfig
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationReader
import edu.kit.ifv.domain.simulation.parser.binary.FixedDestinationReader
import edu.kit.ifv.domain.simulation.parser.binary.FixedDestinationWriter
import edu.kit.ifv.domain.simulation.parser.createFixedDestinationCsvParser
import edu.kit.ifv.utils.Identifiable
import edu.kit.ifv.utils.csv.CsvParser
import java.nio.file.Path

/**
 * Applies fixed destinations to planned activities of persons.
 *
 * This step loads fixed destination data from a [resource] and updates the locations
 * of matching planned activities. It also sets the location for home activities
 * based on the person's household location.
 *
 * @receiver The simulation context [CTXT].
 * @param CTXT The context type. Must implement [HasZoneRepo] for [Zone] and [HasPersonRepo].
 * @param CFG The configuration type. Must implement [ActivityTypesConfig] and [SourceFilesConfig].
 * @param P The person type. Must implement [Identifiable] for [PersonId] and [domain.simulation.data.person.HasHousehold].
 * @param H The household type. Must implement [Identifiable] for [HouseholdId] and [HasStandardLocation].
 * @param repository The mutable repository of persons. Provided via context.
 * @param activityRepo The mutable repository of planned activities to update. Provided via context.
 * @param config The configuration. Provided via context.
 * @param homeActivity The [ActivityType] that represents being at home.
 * @param resource The resource containing fixed destination data. Defaults to [fixedDestinationCsv].
 */
context(
    repository: MutableRepository<P, PersonId>,
    activityRepo: MutableRepository<MutablePlannedActivity, ActivityId>,
    config: CFG
)
fun <CTXT, CFG, P, H> CTXT.fixedDestinations(
    homeActivity: ActivityType,
    resource: Resource<ActivityLocation> = fixedDestinationCsv(),
) where CTXT : HasZoneRepo<*, Zone<HasRegionType>>,
        CTXT : HasLocationRepo<StandardLocation, StandardLocation>,
        CTXT : HasPersonRepo<*, *>, // TODO unify HasPersonRepo with P
        P : Identifiable<PersonId>, P : HasHousehold<H>,
        H : Identifiable<HouseholdId>, H : HasStandardLocation,
        CFG : ActivityTypesConfig, CFG : SourceFilesConfig {
    val fixedLocationsById:
        MutableMap<PersonId, Map<ActivityType, ActivityLocation>> = mutableMapOf()
    modelStep("load fixed destination csv") {
        fixedLocationsById.putAll(
            resource.elements.groupBy {
                it.personId
            }.mapValues { (_, locations) ->
                locations.associateBy { it.activityType }
            },
        )
    }

    updateEachStep<CTXT, MutablePlannedActivity, ActivityId>(
        name = "apply fixed destinations to planned activities",
    ) { activity ->

        fixedLocationsById[activity.person]?.get(activity.activityType)?.also {
            activity.location = it.location
        }

        if (activity.activityType == homeActivity) {
            val household = repository[activity.person]!!.household
            activity.location = household.location
        }
    }
}

/**
 * Creates a CSV resource for fixed destinations.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasPersonRepo] and [HasZoneRepo] for [Zone].
 * @param CFG The configuration type. Must implement [SourceFilesConfig] and [ActivityTypesConfig].
 * @param config The configuration. Provided via context.
 * @param parser The CSV parser for fixed destinations. Defaults to [fixedDestinationCsvParser].
 * @param path The path to the fixed destination CSV file. Defaults to [config.sourceFiles.fixedDestinationCSV].
 * @param delimiter The CSV delimiter. Defaults to [config.sourceFiles.defaultCsvDelimiter].
 * @param binaryCache Optional configuration for binary caching. Defaults to [binaryFixedDestinationFormat].
 * @return A [Resource] representing the fixed destination CSV.
 */
context(config: CFG)
fun <C, CFG> C.fixedDestinationCsv(
    parser: CsvParser<ActivityLocation> = fixedDestinationCsvParser(),
    path: Path = config.sourceFiles.fixedDestinationCSV,
    delimiter: String = config.sourceFiles.defaultCsvDelimiter,
    binaryCache: BinaryCacheConfig<ActivityLocation>? = binaryFixedDestinationFormat(),
): Resource<ActivityLocation> where
                                    C : HasPersonRepo<*, *>,
                                    C : HasZoneRepo<*, Zone<HasRegionType>>,
                                    C : HasLocationRepo<StandardLocation, StandardLocation>,
                                    CFG : SourceFilesConfig,
                                    CFG : ActivityTypesConfig =
    CsvResource(path, parser, delimiter).let { csv ->
        binaryCache?.let {
            csv.cachedCsv(it)
        } ?: csv
    }.cachingCreatedLocations(mutableLocationRepository, BinaryLocationReader(zoneConverter = ::getZone))
// TODO add csv validation

/**
 * Creates a CSV parser for fixed destinations.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasPersonRepo] and [HasZoneRepo] for [Zone].
 * @param CFG The configuration type. Must implement [ActivityTypesConfig].
 * @param config The configuration. Provided via context.
 * @param customizeCsvConfig Lambda to customize the [FixedDestinationCsvConfig].
 * @return A [CsvParser] for [ActivityLocation].
 */
context(config: CFG)
fun <C, CFG> C.fixedDestinationCsvParser(
    customizeCsvConfig: FixedDestinationCsvConfig.() -> Unit = {},
): CsvParser<ActivityLocation>
where C : HasPersonRepo<*, *>,
      C : HasZoneRepo<*, Zone<HasRegionType>>,
      C : HasLocationRepo<StandardLocation, StandardLocation>,
      CFG : ActivityTypesConfig =
    createFixedDestinationCsvParser(
        FixedDestinationCsvConfig(
            columns = FixedDestinationColumns(),
            personsExists = personRepository::contains,
            activityTypes = config.activityTypes,
            zoneConverter = ::getZone,
            locationConverter = { point, zone, roadAccess ->
                // the legacy format has no location ids, each fixed destination gets a new one
                val location = LocationId.withNewLocations { StandardLocation(point, zone, roadAccess) }
                mutableLocationRepository.addElements("Add fixed destinations", listOf(location))
                location.id
            },
            // files of the synthesis have location ids (columns FixedDestinationColumns.SYNTHESIS for its own
            // format), load the locations first
            knownLocation = { getLocation(it).id },
            errorHandling = config.errorHandling,
        ).also {
            it.customizeCsvConfig()
        },
    )

/**
 * Creates a binary cache configuration for fixed destinations.
 *
 * @receiver The simulation context [C].
 * @param C The context type. Must implement [HasZoneRepo] for [Zone].
 * @param CFG The configuration type. Must implement [SourceFilesConfig] and [ActivityTypesConfig].
 * @param config The configuration. Provided via context.
 * @return A [BinaryCacheConfig] instance.
 */
context(config: CFG)
fun <C, CFG> C.binaryFixedDestinationFormat(): BinaryCacheConfig<ActivityLocation>
    where C : HasZoneRepo<*, Zone<HasRegionType>>, CFG : SourceFilesConfig, CFG : ActivityTypesConfig =
    BinaryCacheConfig<ActivityLocation>(
        cacheRootPath = config.cachePath,
        binaryReader = FixedDestinationReader(
            activityTypeConverter = config.activityTypes,
        ),

        binaryWriter = FixedDestinationWriter,
    )
