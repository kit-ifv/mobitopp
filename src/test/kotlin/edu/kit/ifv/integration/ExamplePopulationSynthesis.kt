package edu.kit.ifv.integration
import edu.kit.ifv.NetfileParser
import edu.kit.ifv.VisumLocale
import edu.kit.ifv.application.config.locations.LocationGenerationConfig
import edu.kit.ifv.application.config.locations.createLocationService
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.enums.legacyChoiceModelPurposes
import edu.kit.ifv.domain.shared.location.DistanceMetric
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasVisumId
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.synthesis.AttractivenessModelParser
import edu.kit.ifv.domain.synthesis.GenerateFromFlatInput
import edu.kit.ifv.domain.synthesis.PopulationSynthesis
import edu.kit.ifv.domain.synthesis.SeededProvider
import edu.kit.ifv.domain.synthesis.assignAmountOfCars
import edu.kit.ifv.domain.synthesis.assignEconomicStatus
import edu.kit.ifv.domain.synthesis.assignHouseholdLocations
import edu.kit.ifv.domain.synthesis.assignOpportunities
import edu.kit.ifv.domain.synthesis.assignTransitCardOwnership
import edu.kit.ifv.domain.synthesis.attributes.household.MaximumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.MaximumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.HouseholdFactory
import edu.kit.ifv.domain.synthesis.behavior.activitygeneration.ActiToppNGGenerator
import edu.kit.ifv.domain.synthesis.behavior.cars.amount.standardAssignmentByRegionSize
import edu.kit.ifv.domain.synthesis.behavior.cars.generation.SamplingCarGeneration
import edu.kit.ifv.domain.synthesis.behavior.cars.ownership.UnfilteredSeniority
import edu.kit.ifv.domain.synthesis.behavior.economicstatus.OECDAssigner
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.UseClosestLocation
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.bandwidth.BandwidthLocator
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommunityBasedGroupLocator
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommuterDemandsMatrix
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommuterDistance
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.primarySchool
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.secondarySchool
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.work
import edu.kit.ifv.domain.synthesis.behavior.transitpass.AssignByDiscreteChoice
import edu.kit.ifv.domain.synthesis.behavior.transitpass.YesTransitPass
import edu.kit.ifv.domain.synthesis.behavior.transitpass.transitPassChoiceModel
import edu.kit.ifv.domain.synthesis.generateOpportunities
import edu.kit.ifv.domain.synthesis.results.legacy.writeLegacyOutput
import edu.kit.ifv.mobitopp.actitoppNG.enums.AreaType
import edu.kit.ifv.readPolyZones
import edu.kit.ifv.units.Hemisphere
import edu.kit.ifv.units.kilometers
import org.locationtech.jts.geom.Point
import kotlin.io.path.Path
import kotlin.random.Random

private val attractivenessModelPath = Path("src/test/resources/synthesis/attractivities.csv")
private val visumNetwork = Path("src/test/resources/synthesis/leopoldshafen.net")
private val locationGenerationConfig = Path("src/test/resources/synthesis/leopoldshafen-location-generation.yaml")

private data class ExampleZoneAttributes(override val visumId: Int, override val regionType: RegionType) :
    HasVisumId,
    HasRegionType

private class ExampleZone(override val id: LocationId, override val attributes: ExampleZoneAttributes) :
    Zone<ExampleZoneAttributes> {
    override lateinit var centroidLocation: Point
}

/** The zones of the Visum net file that have a polygon, the zone id is the Visum zone number. */
private fun exampleZones(): List<Zone<ExampleZoneAttributes>> {
    val locale = VisumLocale().apply { connector { travelTimeCar = "T0_TSYS(P)" } }
    val parser = NetfileParser(file = visumNetwork, locale = locale, utmZone = 32, utmHemisphere = Hemisphere.NORTHERN)
    return parser.readPolyZones().filter { it.area.isNotEmpty() }.map { polyZone ->
        val visumId = polyZone.id.rawValue
        ExampleZone(
            LocationId.create(visumId.toZoneId()),
            ExampleZoneAttributes(visumId, RegioStaR17.URBAN_AREA_METRO),
        ).apply {
            val polygons = polyZone.area
            centroidLocation = polygons.first().factory.createMultiPolygon(polygons.toTypedArray()).centroid
                .also { it.srid = polygons.first().srid }
        }
    }
}

@Suppress(
    "LongMethod",
    "MagicNumber",
) // I agree that the method is long, but right now I don't know how to simplify without breaking the read flow
fun examplePopulationSynthesis() {
    val attractivenessModel = AttractivenessModelParser.parse(attractivenessModelPath, legacyChoiceModelPurposes)
    val zones = exampleZones()

    val populationSynthesis = PopulationSynthesis.configure(
        surveyPopulation = GenerateFromFlatInput.fromPath("src/test/resources/synthesis/SurveyPopulation.csv"),
        zones = zones,
    ) {
        outputDirectory = Path("src/test/resources/tempOutput")
    }
    val randomProvider = SeededProvider<MaximumHouseholdAttributes, MaximumPersonAttributes>(
        42L,
        personRandomSpawner = { l, pers -> Random(l + pers.hashCode()) },
    )

    populationSynthesis.execute(randomProvider = randomProvider) {
        // land use, road network and weights, see the yaml file
        val locations = LocationGenerationConfig.read(locationGenerationConfig).createLocationService(
            zones,
            LegacyActivityType::valueOf,
            locationRepository,
            randomProvider::provideFor,
        )
        val opportunities = generateOpportunities(locations)
        // fixed destinations choose a zone (its centroid), assignOpportunities then picks an opportunity in it
        val primarySchools = opportunities.centroidsOfZonesWith(LegacyActivityType.EDUCATION_PRIMARY)
        val secondarySchools = opportunities.centroidsOfZonesWith(LegacyActivityType.EDUCATION_SECONDARY)
        val works = opportunities.centroidsOfZonesWith(LegacyActivityType.WORK)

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

        assignHouseholdLocations(LegacyActivityType.HOME, locations)

        assignEconomicStatus {
            OECDAssigner.default()
        }

        assignAmountOfCars {
            standardAssignmentByRegionSize {
                locationRepository.require(it)
            }
        }

        assignTransitCardOwnership {
            AssignByDiscreteChoice(
                parameters = YesTransitPass,
                model = transitPassChoiceModel,
            )
        }

        assignFixedDestinations {
            val distanceMetric: DistanceMetric = DistanceMetric { lo1, lo2 ->
                1.kilometers
            }
            primarySchool {
                activityType = LegacyActivityType.EDUCATION_PRIMARY
                assignmentStrategy = UseClosestLocation(
                    primarySchools,
                    locationResolver = locationRepository::require,
                )
            }
            secondarySchool {
                activityType = LegacyActivityType.EDUCATION_SECONDARY
                assignmentStrategy =
                    BandwidthLocator(
                        distanceMetric,
                        locationRepository::require,
                        secondarySchools,
                        attractivenessModel,
                        LegacyActivityType.EDUCATION_SECONDARY,
                    )
            }
            work {
                activityType = LegacyActivityType.WORK
                assignmentStrategy = CommunityBasedGroupLocator(
                    // all zones are in Eggenstein-Leopoldshafen, everybody works there
                    demands = CommuterDemandsMatrix.parse(
                        Path("src/test/resources/synthesis/leopoldshafen-zone-to-community.csv"),
                        Path("src/test/resources/synthesis/leopoldshafen-commuters.csv"),
                    ),
                    strategy = CommuterDistance(distanceMetric = distanceMetric),
                    potentialLocations = works.map { it.id },
                )
            }
        }
        assignOpportunities(opportunities)

        spawnCars(
            generationStrategy = SamplingCarGeneration(
                resolveLocation = locationRepository::require,
                randomGenerator = { Random(it.hashCode()) },
            ),
            assignStrategy = UnfilteredSeniority(),
        )
        assignActivities {
            ActiToppNGGenerator(legacyChoiceModelPurposes) {
                AreaType.UNKNOWN
            }
        }
        // TODO reenable sharing memberships. MAybe in restatt
        //        assignSharingMemberships {
        //            provider("Stadtmobil") {
        //                AssignmentStrategy.viaChoiceModel(
        //                    modelStructure = TODO(),
        //                    parameters = TODO()
        //                ) {
        //                    it.household
        //                }
        //            }
        //        }
        writeLegacyOutput()
        println("Finished")
    }
}

fun main() {
    examplePopulationSynthesis()
}
