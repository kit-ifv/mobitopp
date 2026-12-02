@file:Suppress("FunctionNameMaxLength")

package edu.kit.ifv.domain.synthesis.fixedDestinations
import edu.kit.ifv.BIELEFELD
import edu.kit.ifv.ZoneTestAttributesFake
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.MaximalZone
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommunityNumber
import edu.kit.ifv.domain.synthesis.behavior.fixeddestinations.communitybased.CommuterDemandsMatrix
import org.junit.jupiter.api.Test
import kotlin.io.path.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommuterDemandsMatrixTest {
    val bielefeld = StandardLocation.fromPoint(BIELEFELD)

    @Test
    fun communityConfiguration() {
        val c1 = CommunityNumber(1)
        val c2 = CommunityNumber(2)
        val demands = CommuterDemandsMatrix(converter = { throw NotImplementedError() })
        assertEquals(0.0, demands[1, 2])
        assertEquals(0.0, demands[c1, c2])
        demands[1, 2] = 1.0

        assertEquals(1.0, demands[1, 2])
        assertEquals(1.0, demands[c1, c2])
        assertEquals(0.0, demands[2, 1])
        assertEquals(0.0, demands[c2, c1])

        demands[c2, c1] = 2.0

        assertEquals(2.0, demands[2, 1])
        assertEquals(2.0, demands[c2, c1])
        assertEquals(3.0, demands.total)
    }

    @Test
    fun copyDoesNotAlter() {
        val demands = CommuterDemandsMatrix(converter = { CommunityNumber(2) })
        demands[1, 2] = 1.0
        demands[1, 3] = 1.5
        val concreteDemands = demands[1]

        assertTrue(concreteDemands.isSaturated(1))
        assertFalse(concreteDemands.isSaturated(2))
        assertFalse(concreteDemands.isSaturated(3))

        assertEquals(1.0, concreteDemands[2])
        assertEquals(1.5, concreteDemands[3])
        val copy = concreteDemands.copy()

        copy.decreaseDemandFor(bielefeld.id)
        assertEquals(1.0, concreteDemands[2])
        assertEquals(1.5, concreteDemands[3])
        assertEquals(0.0, copy[1])
        assertEquals(0.0, copy[2])
        assertTrue(copy.isSaturated(2))
        assertFalse(concreteDemands.isSaturated(2))

        assertEquals(1.5, copy[3])
    }

    @Test
    fun decreaseDemandForNonexistingDoesNothing() {
        val demands = CommuterDemandsMatrix(converter = { CommunityNumber(1) })
        val demandFor = demands[1]
        demandFor.decreaseDemandFor(bielefeld.id)
        assertEquals(0.0, demandFor[1])
        demandFor[1] = 1.0
        assertEquals(1.0, demandFor.total)
        assertEquals(1.0, demandFor[1])
    }

    @Test
    fun containsWorksProperly() {
        val demands = CommuterDemandsMatrix(converter = { CommunityNumber(2) })
        demands[1, 2] = 1.0
        demands[1, 3] = 1.5
        val concreteDemands = demands[1]
        assertFalse(concreteDemands.contains(1))
        assertTrue(concreteDemands.contains(2))
        assertTrue(concreteDemands.contains(3))
        assertEquals(2.5, demands.total)
        concreteDemands.decreaseDemandFor(bielefeld.id)
        assertEquals(2.5, demands.total) // Should be copied and thus unaffected
        assertEquals(1.5, concreteDemands.total)

        assertEquals(0.0, concreteDemands[2])
        assertTrue(concreteDemands.contains(2))
    }

    @Test
    fun decreaseDemand() {
        val demands = CommuterDemandsMatrix(converter = { CommunityNumber(2) })
        val demandFor = demands[1]
        demandFor[2] = 1.5
        demandFor.decreaseDemandFor(CommunityNumber(2))
        assertEquals(0.5, demandFor[2])
    }

    @Test
    fun properParsing() {
        val demands = CommuterDemandsMatrix.parseRastatt()
        assertEquals(demands.convert(6113.toZone().id), CommunityNumber(8216043))
        assertEquals(demands.convert(10015.toZone().id), CommunityNumber(10015))
        assertEquals(demands.convert(6650.toZone().id), CommunityNumber(8211000))
        assertEquals(demands.convert(6114.toZone().id), CommunityNumber(8216043))

        val demandFor = demands[8216052]
        assertTrue(10002 in demandFor)
        assertEquals(0.0, demandFor[10002])

        assertTrue(10006 in demandFor)
        assertEquals(42.0, demandFor[10006])
    }

    @Test
    fun parseNonexistingCommunity() {
        val demands = CommuterDemandsMatrix.parseRastatt()
        assertEquals(CommunityNumber.INVALID, demands.convert(42.toZone().id))
    }

    private fun Number.toZone(): MaximalZone = MaximalZone(
        LocationId.create(toZoneId()),
        ZoneTestAttributesFake(),
    )

    private fun CommuterDemandsMatrix.Companion.parseRastatt(): CommuterDemandsMatrix = parse(
        Path("src/test/resources/synthesis/zone-to-community.csv"),
        Path("src/test/resources/synthesis/commuters-rastatt.csv"),
    )
}
