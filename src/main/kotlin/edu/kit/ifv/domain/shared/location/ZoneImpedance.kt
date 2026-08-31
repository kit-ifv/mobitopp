package edu.kit.ifv.domain.shared.location
import edu.kit.ifv.domain.shared.enums.Mode
import edu.kit.ifv.domain.shared.location.zone.CostZoneMetric
import edu.kit.ifv.domain.shared.location.zone.DistanceZoneMetric
import edu.kit.ifv.domain.shared.location.zone.DurationZoneMetric
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.units.Currency
import edu.kit.ifv.units.Distance
import edu.kit.ifv.utils.units.Time
import kotlin.time.Duration

interface ZoneImpedance : Impedance {
    override fun costMetric(mode: Mode, time: Time): CostZoneMetric
    override fun distanceMetric(mode: Mode): DistanceZoneMetric
    override fun durationMetric(mode: Mode, time: Time): DurationZoneMetric

    override fun cost(from: LocationId, to: LocationId, mode: Mode, time: Time): Currency = cost(
        from.zoneId,
        to.zoneId,
        mode,
        time,
    )

    override fun distance(from: LocationId, to: LocationId, mode: Mode): Distance = distance(from.zoneId, to.zoneId, mode)

    override fun duration(from: LocationId, to: LocationId, mode: Mode, time: Time): Duration = duration(
        from.zoneId,
        to.zoneId,
        mode,
        time,
    )

    fun cost(from: ZoneId, to: ZoneId, mode: Mode, time: Time): Currency = costMetric(mode, time).evaluate(from.toLocationId(), to.toLocationId())
    fun distance(from: ZoneId, to: ZoneId, mode: Mode): Distance = distanceMetric(mode).evaluate(from.toLocationId(), to.toLocationId())
    fun duration(from: ZoneId, to: ZoneId, mode: Mode, time: Time): Duration = durationMetric(
        mode,
        time,
    ).evaluate(from.toLocationId(), to.toLocationId())
}
