package edu.kit.ifv.domain.simulation.parser

import edu.kit.ifv.TestZone
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.OpportunityLocation
import edu.kit.ifv.domain.shared.location.PointAndRoadPositionParser
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationReader
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationWriter
import edu.kit.ifv.domain.synthesis.results.fastcsv.writers.writeLocations
import edu.kit.ifv.domain.synthesis.results.legacy.LegacyOpportunityOutput
import edu.kit.ifv.units.share
import edu.kit.ifv.utils.ErrorHandling
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.bufferedWriter
import kotlin.io.path.readLines
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Opportunities keep their purpose and attractivity in the location CSV and binary files. */
class OpportunityLocationIOTest {
    @TempDir
    lateinit var dir: Path

    private val zone = TestZone(3)

    private fun location(localId: Long) = StandardLocation(
        LocationId.create(zone.zoneId, localId),
        PointCreator.createWGS(8.4, 49.0 + localId / 1000.0),
        zone,
        RoadAccess(17L + localId, 0.25.share()),
    )

    private val home = location(1)
    private val work = OpportunityLocation(location(2), LegacyActivityType.WORK, 12.5)
    private val school = OpportunityLocation(location(3), LegacyActivityType.EDUCATION_PRIMARY, 1.0)
    private val locations = listOf(home, work, school)

    private fun csvParser(withPurposes: Boolean = true) = createLocationCsvParser(
        LocationCsvConfig(
            getZone = { zone },
            purposes = LegacyActivityType.takeIf { withPurposes },
        ),
    )

    private fun writeCsv(): Path = dir.resolve("locations.csv").also { file ->
        file.bufferedWriter().use { locations.writeLocations(it) }
    }

    @Test
    fun `the csv has purpose code and attractivity of opportunities, empty for other locations`() {
        val lines = writeCsv().readLines()

        assertEquals("id;x;y;road_id;road_pos;purpose;attractivity", lines.first())
        assertEquals(listOf("", ""), lines[1].split(";").takeLast(2))
        assertEquals(listOf(LegacyActivityType.WORK.code.toString(), "12.5"), lines[2].split(";").takeLast(2))
    }

    @Test
    fun `opportunities are read back from the csv`() {
        val read = csvParser().parse(writeCsv()).toList()

        assertEquals(locations, read)
        assertIs<OpportunityLocation<*>>(read[1])
        assertEquals(LegacyActivityType.WORK, (read[1] as OpportunityLocation<*>).purpose)
    }

    @Test
    fun `files without purpose column are read as plain locations`() {
        val file = dir.resolve("old.csv")
        file.writeText("id;x;y;road_id;road_pos\n${home.id.value};8.4;49.001;18;0.25\n")

        assertEquals(listOf<StandardLocation>(home), csvParser(withPurposes = false).parse(file).toList())
    }

    @Test
    fun `reading opportunities requires the activity types`() {
        val file = writeCsv()

        // the rows of opportunities fail and are reported and skipped by the error handling of the parser
        val parser = createLocationCsvParser(
            LocationCsvConfig(getZone = { zone }, errorHandling = ErrorHandling.ERROR),
        )
        assertEquals(listOf<StandardLocation>(home), parser.parse(file).toList())
    }

    @Test
    fun `opportunities are read back from the binary cache`() {
        val file = dir.resolve("locations.bin")
        BinaryLocationWriter.toBinary(file, locations)

        val read = BinaryLocationReader({ zone }, LegacyActivityType).fromBinary(file)

        assertEquals(locations, read)
    }

    @Test
    fun `the legacy opportunity file has the format of legacy mobiTopp`() {
        val row = LegacyOpportunityOutput.convert(work).split(";")

        assertEquals(listOf("3", "WORK", "(8.4,49.002: 19, 0.25)", "13", "8.4", "49.002"), row)
        // the location column is readable by the parser of legacy location strings
        val (point, roadAccess) = PointAndRoadPositionParser.parseWGS.parse(row[2])
        assertEquals(work.position, point)
        assertEquals(work.attributes.roadAccess, roadAccess)
    }

    @Test
    fun `fixed destinations are read by activity type code, names of legacy files still work`() {
        val file = dir.resolve("fixedDestination.csv")
        file.writeText(
            "personOid;activityType;zoneId;location\n" +
                "1;${LegacyActivityType.WORK.code};3;(8.4,49.0: 5, 0.5)\n" +
                "2;EDUCATION_PRIMARY;3;(8.4,49.0: 5, 0.5)\n",
        )
        val parser = createFixedDestinationCsvParser(
            FixedDestinationCsvConfig(
                personsExists = { true },
                zoneConverter = { zone },
                locationConverter = { _, _, _ -> home.id },
                activityTypes = LegacyActivityType,
            ),
        )

        val read = parser.parse(file).toList()

        assertEquals(
            listOf(LegacyActivityType.WORK, LegacyActivityType.EDUCATION_PRIMARY),
            read.map { it.activityType },
        )
    }
}
