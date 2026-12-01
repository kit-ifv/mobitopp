package edu.kit.ifv.domain.simulation.parser
import edu.kit.ifv.domain.shared.data.household.HouseholdId
import edu.kit.ifv.domain.shared.enums.household.EconomicStatus
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.household.MutableHousehold
import edu.kit.ifv.units.CurrencyUnit
import edu.kit.ifv.utils.CodePlan
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.csv.CsvParser
import edu.kit.ifv.utils.csv.Row
import edu.kit.ifv.utils.csv.currency
import edu.kit.ifv.utils.csv.decode
import edu.kit.ifv.utils.csv.int
import edu.kit.ifv.utils.csv.long
import edu.kit.ifv.utils.csv.withFilter
import org.locationtech.jts.geom.Point

// household csv parsers
data class HouseholdCsvConfig(
    var columns: HouseholdColumns = HouseholdColumns(),
    var getZone: (ZoneId) -> Zone<HasRegionType>, // TODO maybe Row.() -> Zone instead to be more flexible
    var locationParser: (Point, Zone<HasRegionType>, RoadAccess) -> LocationId,
    /** Resolves a location id of the location column, e.g. checks that it is in the location repository. */
    var knownLocation: (LocationId) -> LocationId = { it },
    var roadPositionParser: PointAndRoadPositionParser = PointAndRoadPositionParser.parseWGS,
    var incomeUnit: CurrencyUnit,
    var economicStatusCodes: CodePlan<EconomicStatus>,
    var filter: HouseholdColumns.(Row) -> Boolean = { true },
    var errorHandling: ErrorHandling = ErrorHandling.WARNING,
    val seed: Long,
)

fun createHouseholdCsvParser(householdCsvConfig: HouseholdCsvConfig) = householdCsvConfig.run {
    val parser = CsvParser.Companion(errorHandling) { row ->

        MutableHousehold(
            id = HouseholdId(row.long(columns.hhIdColumn)),
            seed,
        ) {
            householdNumber = row.long(columns.hhNumberColumn)
            surveyYear = row.int(columns.yearColumn)
            domCode = row.int(columns.domCodeColumn)
            type = row.int(columns.typeColumn)
            incomePerMonth = row.currency(columns.incomeColumn, incomeUnit)
            economicStatus = row.decode(columns.economicalStatusColumn, economicStatusCodes)

            location = row(columns.locationColumn) { value ->
                // a location id (synthesis output) or the location string of legacy files, which have no ids
                value.trim().toLongOrNull()?.let { knownLocation(LocationId(it)) } ?: run {
                    val (point, roadAccess) = roadPositionParser.parse(value)
                    locationParser(point, getZone(ZoneId(row.long(columns.zoneColumn))), roadAccess)
                }
            }
        }
    }
    val filterWrap: (Row) -> Boolean = { columns.filter(it) }
    parser.withFilter(filterWrap)
}

data class HouseholdColumns(
    val hhNumberColumn: String = "householdNumber",
    val hhIdColumn: String = "householdId",
    val yearColumn: String = "year",
    val zoneColumn: String = "homeZone",
    val locationColumn: String = "homeLocation",
    val domCodeColumn: String = "domCode",
    val typeColumn: String = "type",
    val incomeColumn: String = "income",
    val economicalStatusColumn: String = "economicalStatus",
)
