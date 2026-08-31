package edu.kit.ifv.domain.simulation.parser

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.StandardLocationImpl
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.csv.CsvParser
import edu.kit.ifv.utils.csv.Row
import edu.kit.ifv.utils.csv.long
import edu.kit.ifv.utils.csv.withFilter

data class LocationCsvConfig(
    var columns: LocationColumns = LocationColumns(),
    var getZone: (HasZoneCorrespondence) -> Zone<HasRegionType>, // TODO maybe Row.() -> Zone instead to be more flexible
    var roadPositionParser: PointAndRoadPositionParser = PointAndRoadPositionParser.parseWGS,
    var filter: LocationColumns.(Row) -> Boolean = { true },
    var errorHandling: ErrorHandling = ErrorHandling.WARNING,
)

fun createLocationCsvParser(locationCsvConfig: LocationCsvConfig) = locationCsvConfig.run {
    val parser = CsvParser.Companion(errorHandling) { row ->
        val id = LocationId(row.long(columns.idColumn))
        val (point, roadAccess) = row(columns.locationColumn, roadPositionParser::parse)

        StandardLocationImpl(
            id = id,
            zone = getZone(id),
            position = point,
            roadAccess = roadAccess,
        )
    }
    val filterWrap: (Row) -> Boolean = { columns.filter(it) }
    parser.withFilter(filterWrap)
}

data class LocationColumns(
    val idColumn: String = "id",
    val locationColumn: String = "location",
)