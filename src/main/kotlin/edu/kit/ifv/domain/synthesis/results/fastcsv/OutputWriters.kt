package edu.kit.ifv.domain.synthesis.results.fastcsv
import edu.kit.ifv.application.config.subconfigs.defaultLocationCSV
import java.io.Writer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories

data class OutputWriters(
    var householdWriter: Writer? = null,
    var personWriter: Writer? = null,
    var carWriter: Writer? = null,
    var activityWriter: Writer? = null,
    var fixedDestinationWriter: Writer? = null,
    var locationWriter: Writer? = null,
//    var opportunitiesWriter: Writer? = null,
) {
    companion object {
        /**
         * Produces the directory and sets the writers to the standard format. note that opportunities are not
         * logged and left to be null - because we dont really know why the old code wrote them in the first place
         */
        fun useDirectoryForCSV(path: Path): OutputWriters {
            path.createDirectories() // Ensure the path exists
            val outputWriters = OutputWriters()

            // same name the simulation reads by default
            outputWriters.locationWriter = Files.newBufferedWriter(path.resolve(defaultLocationCSV))
            outputWriters.householdWriter = Files.newBufferedWriter(path.resolve("household.csv"))
            outputWriters.personWriter = Files.newBufferedWriter(path.resolve("person.csv"))
            outputWriters.activityWriter = Files.newBufferedWriter(path.resolve("activities.csv"))
            outputWriters.fixedDestinationWriter = Files.newBufferedWriter(path.resolve("fixeddestinations.csv"))
            outputWriters.carWriter = Files.newBufferedWriter(path.resolve("cars.csv"))

            return outputWriters
        }
    }
}
