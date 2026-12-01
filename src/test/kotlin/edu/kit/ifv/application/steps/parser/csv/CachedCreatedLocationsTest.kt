package edu.kit.ifv.application.steps.parser.csv

import edu.kit.ifv.TestZone
import edu.kit.ifv.core.modelsteps.resources.BinaryCacheConfig
import edu.kit.ifv.core.modelsteps.resources.CsvResource
import edu.kit.ifv.core.modelsteps.resources.MapRepository
import edu.kit.ifv.core.modelsteps.resources.Resource
import edu.kit.ifv.core.modelsteps.resources.cachedCsv
import edu.kit.ifv.domain.shared.enums.household.EconomicStatus
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.simulation.data.household.MutableHousehold
import edu.kit.ifv.domain.simulation.parser.HouseholdCsvConfig
import edu.kit.ifv.domain.simulation.parser.binary.BinaryHouseholdReader
import edu.kit.ifv.domain.simulation.parser.binary.BinaryHouseholdWriter
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationReader
import edu.kit.ifv.domain.simulation.parser.createHouseholdCsvParser
import edu.kit.ifv.domain.synthesis.attributes.household.MaximumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.results.legacy.LegacyHouseholdOutput
import edu.kit.ifv.units.CurrencyUnit
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Locations created while parsing legacy files are restored when the binary cache is read. */
class CachedCreatedLocationsTest {
    @TempDir
    lateinit var dir: Path

    private val zone = TestZone(3)

    /** A legacy household file with the home locations [locations] (location strings or ids). */
    private fun householdCsv(vararg locations: String): Path {
        val header = LegacyHouseholdOutput<MaximumHouseholdAttributes>().header
        fun row(id: Int, location: String): String {
            val values = mapOf(
                "householdId" to "$id", "year" to "1970", "householdNumber" to "-1", "domCode" to "-1",
                "type" to "2", "homeZone" to "3", "homeLocation" to location, "economicalStatus" to "3",
                "income" to "2250.0",
            )
            return header.joinToString(";") { values[it] ?: "0" }
        }
        return dir.resolve("household.csv").also {
            it.writeText(
                (listOf(header.joinToString(";")) + locations.mapIndexed { i, location -> row(i + 1, location) })
                    .joinToString("\n", postfix = "\n"),
            )
        }
    }

    private val csv: Path by lazy { householdCsv("(8.4,49.0: 5, 0.5)", "(8.5,49.1: 6, 0.25)") }

    /**
     * A fresh run: new repository and resource, the parser creates locations like the household csv step. With
     * [sealed], the location repository is sealed before the households are read, like in the short-term model.
     */
    private fun load(
        file: Path = csv,
        sealed: Boolean = false,
    ): Pair<List<MutableHousehold>, MapRepository<StandardLocation, LocationId>> {
        val locations = MapRepository<StandardLocation, LocationId>("location")
        if (sealed) locations.seal()
        val parser = createHouseholdCsvParser(
            HouseholdCsvConfig(
                getZone = { zone },
                locationParser = { point, z, roadAccess ->
                    val location = LocationId.withNewLocations { StandardLocation(point, z, roadAccess) }
                    locations.addElements("Add household location", listOf(location))
                    location.id
                },
                incomeUnit = CurrencyUnit.EUROS,
                economicStatusCodes = EconomicStatus,
                seed = 1,
            ),
        )
        val resource: Resource<MutableHousehold> = CsvResource(file, parser, ";")
            .cachedCsv(BinaryCacheConfig(BinaryHouseholdReader(1), BinaryHouseholdWriter, dir.resolve("cache")))
            .cachingCreatedLocations(locations, BinaryLocationReader({ zone }))
        return resource.elements.toList() to locations
    }

    @Test
    fun `locations created while parsing are restored from the cache`() {
        val (parsed, parsedLocations) = load()
        val (cached, cachedLocations) = load()

        assertEquals(2, parsedLocations.elements.count())
        assertEquals(parsed.map { it.location }, cached.map { it.location })
        assertEquals(parsedLocations.elements.toList(), cachedLocations.elements.toList())
        assertTrue(cached.all { it.location in cachedLocations })
    }

    @Test
    fun `files with location ids are read from the cache into a sealed location repository`() {
        val ids = householdCsv(
            "${LocationId.create(zone.zoneId, 7).value}",
            "${LocationId.create(zone.zoneId, 8).value}",
        )
        val (parsed, _) = load(ids, sealed = true)
        val (cached, cachedLocations) = load(ids, sealed = true)

        assertEquals(parsed.map { it.location }, cached.map { it.location })
        assertEquals(0, cachedLocations.elements.count())
    }

    @Test
    fun `a cache without the created locations is reported`() {
        load()
        dir.resolve("cache/data-cache/household-locations.bin").deleteExisting()

        assertFailsWith<IllegalArgumentException> { load() }
    }
}
