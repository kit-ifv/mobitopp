package edu.kit.ifv.domain.simulation.parser

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.StandardLocationImpl
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.units.share
import edu.kit.ifv.utils.csv.CsvParser
import edu.kit.ifv.utils.csv.Row
import edu.kit.ifv.utils.csv.double
import edu.kit.ifv.utils.csv.long
import edu.kit.ifv.utils.csv.withFilter

/** Parser of location CSV files (`location.csv` of the synthesis), opportunities included. */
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

        val location = StandardLocationImpl(
            id = id,
            zone = getZone(id),
            position = point,
            roadAccess = roadAccess,
        )
        // files without the purpose column (written before opportunities had one) contain no opportunities
        val purposeCode = if (row.hasColumn(columns.purpose)) row(columns.purpose).trim() else ""
        if (purposeCode.isEmpty()) {
            location
        } else {
            val purpose = requireNotNull(purposes) {
                "Location $id is an opportunity, reading its purpose requires the activity type code plan"
            }.decode(purposeCode.toInt())
            OpportunityLocation(location, purpose, row.double(columns.attractivity))
        }
    }
    val filterWrap: (Row) -> Boolean = { columns.filter(it) }
    parser.withFilter(filterWrap)
}
