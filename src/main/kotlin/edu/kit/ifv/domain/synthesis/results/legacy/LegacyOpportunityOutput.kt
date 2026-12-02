package edu.kit.ifv.domain.synthesis.results.legacy

import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.synthesis.results.CSVOutput
import edu.kit.ifv.utils.codes.Encodable
import kotlin.math.roundToInt

/**
 * Opportunities in the format of legacy mobiTopp (`DefaultOpportunityFormat`, file `opportunity.csv`):
 * zone, activity type name, location as `(x,y: roadId, roadPosition)`, attractivity and the coordinates.
 * Legacy mobiTopp reads the attractivity as integer, so it is rounded.
 */
object LegacyOpportunityOutput : CSVOutput<OpportunityLocation<*>> {
    override val header: List<String> =
        listOf("zoneId", "activityType", "location", "attractivity", "locationX", "locationY")

    override fun convert(element: OpportunityLocation<*>): String = element.run {
        val purpose = requireNotNull(purpose as? Encodable) { "Purpose $purpose of opportunity $id has no name" }
        toCSV(
            zoneId.value,
            purpose.description,
            toRecord().legacyStringRepresentation(),
            attractivity.roundToInt(),
            position.x,
            position.y,
        )
    }
}
