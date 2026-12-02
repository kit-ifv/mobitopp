package edu.kit.ifv.domain.simulation.parser

import edu.kit.ifv.TestZone
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.enums.household.EconomicStatus
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.synthesis.attributes.household.MaximumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.results.legacy.LegacyHouseholdOutput
import edu.kit.ifv.units.CurrencyUnit
import edu.kit.ifv.utils.ErrorHandling
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

/** Households and fixed destinations of the synthesis reference their locations by id. */
class SynthesisLocationIdsInputTest {
    @TempDir
    lateinit var dir: Path

    private val zone = TestZone(3)
    private val known = LocationId.create(zone.zoneId, 7)
    private val unknown = LocationId.create(zone.zoneId, 8)
    private val legacyLocation = LocationId.create(zone.zoneId, 99)

    /** Like the location repository: knows [known], fails for other ids. */
    private val knownLocation: (LocationId) -> LocationId = { id ->
        require(id == known) { "unknown location $id" }
        id
    }

    private fun householdFile(location: String): Path {
        val header = LegacyHouseholdOutput<MaximumHouseholdAttributes>().header
        val values = mapOf(
            "householdId" to "1", "year" to "1970", "householdNumber" to "-1", "domCode" to "-1", "type" to "2",
            "homeZone" to "3", "homeLocation" to location, "economicalStatus" to "3", "income" to "2250.0",
        )
        return dir.resolve("household.csv").also {
            it.writeText(header.joinToString(";") + "\n" + header.joinToString(";") { c -> values[c] ?: "0" } + "\n")
        }
    }

    private fun householdParser() = createHouseholdCsvParser(
        HouseholdCsvConfig(
            getZone = { zone },
            locationParser = { _, _, _ -> legacyLocation },
            knownLocation = knownLocation,
            incomeUnit = CurrencyUnit.EUROS,
            economicStatusCodes = EconomicStatus,
            seed = 1,
        ),
    )

    @Test
    fun `household locations of the synthesis are read by id`() {
        val households = householdParser().parse(householdFile(known.value.toString())).toList()

        assertEquals(listOf(known), households.map { it.location })
    }

    @Test
    fun `household location strings of legacy files still create locations`() {
        val households = householdParser().parse(householdFile("(8.4,49.0: 5, 0.5)")).toList()

        assertEquals(listOf(legacyLocation), households.map { it.location })
    }

    private fun fixedDestinationParser(columns: FixedDestinationColumns) = createFixedDestinationCsvParser(
        FixedDestinationCsvConfig(
            columns = columns,
            personsExists = { true },
            zoneConverter = { zone },
            locationConverter = { _, _, _ -> legacyLocation },
            knownLocation = knownLocation,
            activityTypes = LegacyActivityType,
            errorHandling = ErrorHandling.ERROR,
        ),
    )

    @Test
    fun `fixed destinations of the synthesis csv are read by location id`() {
        val file = dir.resolve("fixedDestination.csv")
        file.writeText(
            "personId;activityType;locationId;locationZoneId\n" +
                "1;${LegacyActivityType.WORK.code};${known.value};3\n",
        )

        val read = fixedDestinationParser(FixedDestinationColumns.SYNTHESIS).parse(file).toList()

        assertEquals(listOf(LegacyActivityType.WORK to known), read.map { it.activityType to it.location })
    }

    @Test
    fun `fixed destinations of the legacy output of the synthesis are read by location id`() {
        val file = dir.resolve("fixeddestination.csv")
        file.writeText(
            "personOid;personNumber;householdOid;householdYear;householdNumber;activityType;zoneId;location;" +
                "locationX;locationY\n" +
                "1;-1;1;1970;-1;WORK;3;${known.value};0;0\n" +
                "2;-1;1;1970;-1;WORK;3;(8.4,49.0: 5, 0.5);0;0\n",
        )

        val read = fixedDestinationParser(FixedDestinationColumns()).parse(file).toList()

        assertEquals(listOf(known, legacyLocation), read.map { it.location })
    }

    @Test
    fun `unknown location ids are reported`() {
        val file = dir.resolve("fixedDestination.csv")
        file.writeText("personId;activityType;locationId;locationZoneId\n1;1;${unknown.value};3\n")

        // the parser reports the row and skips it
        assertEquals(emptyList(), fixedDestinationParser(FixedDestinationColumns.SYNTHESIS).parse(file).toList())
    }
}
