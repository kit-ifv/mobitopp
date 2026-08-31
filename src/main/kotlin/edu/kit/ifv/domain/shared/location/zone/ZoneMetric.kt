package edu.kit.ifv.domain.shared.location.zone
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationMetric
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.units.Currency
import edu.kit.ifv.units.Distance
import kotlin.time.Duration

fun interface ZoneMetric<R> : LocationMetric<R> {
    override fun evaluate(origin: LocationId, destination: LocationId): R
}

typealias CostZoneMetric = ZoneMetric<Currency>

typealias DistanceZoneMetric = ZoneMetric<Distance>

typealias DurationZoneMetric = ZoneMetric<Duration>
