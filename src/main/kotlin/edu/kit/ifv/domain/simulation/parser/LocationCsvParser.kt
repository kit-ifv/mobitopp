package edu.kit.ifv.domain.simulation.parser

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.StandardLocationImpl
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.domain.synthesis.results.fastcsv.writers.LocationColumns
import edu.kit.ifv.units.share
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.csv.CsvParser
import edu.kit.ifv.utils.csv.Row
import edu.kit.ifv.utils.csv.double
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
        val id = LocationId(row.long(columns.id))
        LocationId.advancePast(id)
        val point = PointCreator.createWGS(
            x = row.double(columns.x),
            y = row.double(columns.y),
        )
        val roadAccess = RoadAccess(
            roadId = row.long(columns.roadId),
            position = row.double(columns.roadPos).share(),
        )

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

