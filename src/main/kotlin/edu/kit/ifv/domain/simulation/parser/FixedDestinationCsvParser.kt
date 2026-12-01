package edu.kit.ifv.domain.simulation.parser
import edu.kit.ifv.domain.shared.data.person.PersonId
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.ActivityLocation
import edu.kit.ifv.utils.CodePlan
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.csv.CsvParser
import edu.kit.ifv.utils.csv.long
import edu.kit.ifv.utils.csv.withFilter
import org.locationtech.jts.geom.Point

data class FixedDestinationColumns(
    val personOid: String = "personOid",
    val activityType: String = "activityType",
    val location: String = "location",
    val zone: String = "zoneId",
) {
    companion object {
        /** The columns of the fixed destination csv of the synthesis (`FixedDestinationOutput`), with location ids. */
        val SYNTHESIS = FixedDestinationColumns(
            personOid = "personId",
            location = "locationId",
            zone = "locationZoneId",
        )
    }
}

data class FixedDestinationCsvConfig(
    var columns: FixedDestinationColumns = FixedDestinationColumns(),
    var personsExists: (PersonId) -> Boolean,
    var zoneConverter: (ZoneId) -> Zone<HasRegionType>,
    var locationConverter: (Point, Zone<HasRegionType>, RoadAccess) -> LocationId,
    /** Resolves a location id of the location column, e.g. checks that it is in the location repository. */
    var knownLocation: (LocationId) -> LocationId = { it },
    var activityTypes: CodePlan<ActivityType>,
    var pointAndRoadPositionParser: PointAndRoadPositionParser = PointAndRoadPositionParser.parseWGS,
    var errorHandling: ErrorHandling = ErrorHandling.WARNING,
)

fun createFixedDestinationCsvParser(csvConfig: FixedDestinationCsvConfig): CsvParser<ActivityLocation> = csvConfig.run {
    CsvParser(errorHandling) { row ->
        val personId = PersonId(row.long(columns.personOid))
        // by code; files of legacy mobiTopp contain the names of the activity types
        val activityType = row(columns.activityType) { value ->
            value.trim().toIntOrNull()?.let(activityTypes::decode) ?: activityTypes.decode(value.trim())
        }
        val location = row(columns.location) { value ->
            // a location id (synthesis output) or the location string of legacy files, which have no ids
            value.trim().toLongOrNull()?.let { knownLocation(LocationId(it)) } ?: run {
                val (position, roadAccess) = pointAndRoadPositionParser.parse(value)
                locationConverter(position, zoneConverter(ZoneId(row.long(columns.zone))), roadAccess)
            }
        }

        ActivityLocation(personId, activityType, location)
    }.withFilter { row ->
        personsExists(PersonId(row.long(columns.personOid)))
    }
}
