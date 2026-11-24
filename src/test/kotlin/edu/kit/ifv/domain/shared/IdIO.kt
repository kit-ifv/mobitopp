package edu.kit.ifv.domain.shared

import edu.kit.ifv.TEST_ZONE
import edu.kit.ifv.application.config.subconfigs.BaseCSVFiles
import edu.kit.ifv.application.config.subconfigs.CoreCSVConfig
import edu.kit.ifv.application.steps.HasLocationRepo
import edu.kit.ifv.application.steps.HasZoneRepo
import edu.kit.ifv.application.steps.RegionCodesConfig
import edu.kit.ifv.application.steps.SourceFilesConfig
import edu.kit.ifv.application.steps.UnitConfig
import edu.kit.ifv.application.steps.model.simulate
import edu.kit.ifv.application.steps.parser.csv.loadLocations
import edu.kit.ifv.application.steps.parser.csv.locationCsv
import edu.kit.ifv.application.steps.parser.csv.locations
import edu.kit.ifv.core.modelsteps.Cloneable
import edu.kit.ifv.core.modelsteps.Config
import edu.kit.ifv.core.modelsteps.Context
import edu.kit.ifv.core.modelsteps.ExecutionMode
import edu.kit.ifv.core.modelsteps.Simulation
import edu.kit.ifv.core.modelsteps.initReport
import edu.kit.ifv.core.modelsteps.resources.MapRepository
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.core.modelsteps.resources.Repository
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.enums.household.EconomicStatus
import edu.kit.ifv.domain.shared.enums.household.HouseholdType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.MaximalZone
import edu.kit.ifv.domain.synthesis.PopulationSynthesis
import edu.kit.ifv.domain.synthesis.SeededProvider
import edu.kit.ifv.domain.synthesis.SynthesisHousehold
import edu.kit.ifv.domain.synthesis.SynthesisSteps
import edu.kit.ifv.domain.synthesis.attributes.household.MaximumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.household.MaximumHouseholdAttributesImpl
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.MaximumPersonAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.MinimumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.HouseholdFactory
import edu.kit.ifv.domain.synthesis.behavior.householdlocation.AssignAroundPoint
import edu.kit.ifv.domain.synthesis.householdgeneration.SynthesisTest
import edu.kit.ifv.integration.TrivialSynthesis
import edu.kit.ifv.mobitopp.actitoppNG.enums.AreaType
import edu.kit.ifv.units.CurrencyUnit
import edu.kit.ifv.units.DistanceUnit
import edu.kit.ifv.units.euros
import edu.kit.ifv.units.meters
import edu.kit.ifv.utils.CodePlan
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.report.ReportBuilder
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.time.DurationUnit

// Test Config for IdIO
private data class TestContext(
    override val execMode: ExecutionMode = ExecutionMode(),
    override val scenarioName: String = "",
) : Context,
    Cloneable<TestContext>,
    HasLocationRepo<StandardLocation, StandardLocation>,
    HasZoneRepo<MaximalZone, MaximalZone>
{
    override var currentStep: String = ""
    override val report: ReportBuilder = initReport()

    override fun clone() = this.copy()

    override val mutableLocationRepository: MutableRepository<StandardLocation, LocationId> = MapRepository("locations")
    override val mutableZoneRepository: MutableRepository<MaximalZone, LocationId> = MapRepository("zones")
}

// Test Config for IdIO
@Suppress("LongParameterList")
class TestConfig(
    val dataFolder: Path = Path("src/test/temp/IdIO/synthesisResults/"),
    override val distanceUnit: DistanceUnit = DistanceUnit.METERS,
    override val seed: Long = 42L,
    override val errorHandling: ErrorHandling = ErrorHandling.ERROR,
    override val sourceFiles: BaseCSVFiles = CoreCSVConfig(dataRepo = dataFolder, zoneRepo = dataFolder),
    override val cachePath: Path = Path("cache"),
    override val durationUnit: DurationUnit = DurationUnit.MINUTES,
    override val currencyUnit: CurrencyUnit = CurrencyUnit.EUROS,
    override val regionTypeCodes: CodePlan<RegionType> = RegioStaR17,
) : Config,
    SourceFilesConfig,
    UnitConfig,
    RegionCodesConfig

/**
 * Test to check if ids are generated and written correctly and parsed in a simulation.
 * Currently checking for Locations (with TEST_ZONE)
 */
class IdIO : SynthesisTest() {
    var locations = listOf<StandardLocation>()
    val testConfig = TestConfig()

    @Test
    fun locationIO() {

        /*--------------- SYNTHESIS ---------------*/

        val fakeZone = TEST_ZONE

        val populationSynthesis = PopulationSynthesis.configure(
            surveyPopulation = {
                listOf(
                    SynthesisHousehold(attributes = student()),
                    SynthesisHousehold(attributes = student()),
                    SynthesisHousehold(attributes = student()),
                    SynthesisHousehold(attributes = student()),
                    SynthesisHousehold<MaximumHouseholdAttributes, MaximumPersonAttributes>(attributes = student()),
                )
            },
            zones = listOf(fakeZone),
        ) {
            outputDirectory = testConfig.dataFolder
        }

        populationSynthesis.execute(
            randomProvider = SeededProvider(42L, personRandomSpawner = { l, pers ->
                Random(l + pers.hashCode())
            }),
        ) {

            synthesize {
                TrivialSynthesis(
                    surveyHouseholds.map {
                        HouseholdFactory(
                            MaximumHouseholdAttributes::copy,
                            MaximumPersonAttributes::copy,
                        )
                            .createFrom(it)
                    },
                    zones,

                )
            }

            assignLocations {
                AssignAroundPoint(100.meters)
            }

            locations = getLocations()

            writeStandardOutputCSV(testConfig.dataFolder)
        }

        /*--------------- SIMULATION ---------------*/

        // steps {} also runs once in validation mode, where loading steps load nothing, so the checks happen after
        // the simulation on the repository of the executed run (the last assignment).
        lateinit var loadedLocations: Repository<StandardLocation, LocationId>
        Simulation(testConfig) {
            TestContext()
        }.steps {
            mutableZoneRepository.addElements("add fake zone", listOf(fakeZone))

            locations {
                loadLocations(
                    locationCsv(),
                )
            }
            loadedLocations = locationRepository
        }

        assertEquals(locations.size, loadedLocations.size)

        // Checks if every location is accessible by id and contains the same attributes as generated in synthesis
        locations.forEach { location -> assertEquals(location, loadedLocations[location.id]) }

        // Loading advanced the id counter, so a new location never reuses a loaded id
        val newId = LocationId.next(fakeZone)
        assert(locations.all { it.id.getLocalId() < newId.getLocalId() }) { "$newId collides with a loaded id" }
    }
}

fun <AREA, S : MinimumHouseholdAttributes, T : MinimumPersonAttributes> SynthesisSteps<AREA, S, T>.getLocations(): List<StandardLocation> {
    return locationRepository.elements.toList()
}

private fun student(): MaximumHouseholdAttributes = MaximumHouseholdAttributesImpl(
    type = HouseholdType.OTHER_MULTI_PERSON_HH,
    householdSize = 4,
    year = 2005,
    areaTypeCode = AreaType.UNKNOWN.code,
    income = (-500).euros,
    amountOfCars = 0,
    economicStatus = EconomicStatus.VERY_LOW,
)


