package edu.kit.ifv.domain.synthesis.results.fastcsv.writers
import edu.kit.ifv.domain.synthesis.results.FixedDestinationElements
import edu.kit.ifv.domain.synthesis.results.fastcsv.writeCsv
import java.io.Writer

/** Writes the fixed destinations with the id of the location (e.g. an opportunity) and its zone. */
fun Collection<FixedDestinationElements>.writeFixedDestinations(writer: Writer) {
    writeCsv(writer, header = listOf("personId", "activityType", "locationId", "locationZoneId")) {
        buildList {
            add(it.person.personId.toString())
            add(it.activityType.code.toString())
            add(it.location.value.toString())
            add(it.location.zoneId.value.toString())
        }
    }
}
