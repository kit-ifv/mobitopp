package edu.kit.ifv.domain.simulation.parser

import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.domain.synthesis.results.fastcsv.writers.LocationColumns
import edu.kit.ifv.utils.CodePlan
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.csv.Row

/** Settings of the location CSV parser, see [createLocationCsvParser]. */
data class LocationCsvConfig(
    var columns: LocationColumns = LocationColumns(),
    // TODO maybe Row.() -> Zone instead to be more flexible
    var getZone: (HasZoneCorrespondence) -> Zone<HasRegionType>,
    var roadPositionParser: PointAndRoadPositionParser = PointAndRoadPositionParser.parseWGS,
    var filter: LocationColumns.(Row) -> Boolean = { true },
    var errorHandling: ErrorHandling = ErrorHandling.WARNING,
    /** Decodes the purpose codes of opportunities; required if the file contains opportunities. */
    var purposes: CodePlan<ActivityType>? = null,
)
