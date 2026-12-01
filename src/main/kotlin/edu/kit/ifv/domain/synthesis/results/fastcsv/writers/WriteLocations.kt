package edu.kit.ifv.domain.synthesis.results.fastcsv.writers

import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.synthesis.results.fastcsv.writeCsv
import java.io.Writer

/** Writes locations; opportunities (see [OpportunityLocation]) with their purpose code and attractivity. */
fun Collection<StandardLocation>.writeLocations(writer: Writer) {
    writeCsv(writer, header = LocationColumns().getCSVHeader()) {
        buildList {
            add(it.id.value.toString())
            add(it.position.x.toString())
            add(it.position.y.toString())
            add(it.attributes.roadAccess.roadId.toString())
            add(it.attributes.roadAccess.position.toDouble().toString())
            val opportunity = it as? OpportunityLocation<*>
            add(opportunity?.purposeCode?.toString().orEmpty())
            add(opportunity?.attractivity?.toString().orEmpty())
        }
    }
}

data class LocationColumns(
    val id: String = "id",
    val x: String = "x",
    val y: String = "y",
    val roadId: String = "road_id",
    val roadPos: String = "road_pos",
    /** Code of the purpose of an opportunity, empty for other locations. */
    val purpose: String = "purpose",
    /** Attractivity of an opportunity, empty for other locations. */
    val attractivity: String = "attractivity",
) {
    fun getCSVHeader() = listOf(id, x, y, roadId, roadPos, purpose, attractivity)
}
