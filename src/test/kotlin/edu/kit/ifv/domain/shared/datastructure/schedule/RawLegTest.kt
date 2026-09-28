package edu.kit.ifv.domain.shared.datastructure.schedule
import edu.kit.ifv.utils.OTHER
import edu.kit.ifv.utils.START
import edu.kit.ifv.domain.shared.datastructure.schedule.action.Leg
import edu.kit.ifv.utils.units.sinceStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

class RawLegTest {

    @Test
    fun changingTimeChangesDuration() {
        val leg = Leg.fromDuration(0.hours.sinceStart, 2.hours, START, OTHER)
        assertEquals(leg.duration, 2.hours)
        leg.startTime = 1.hours.sinceStart
        assertEquals(leg.duration, 1.hours)
    }
}
