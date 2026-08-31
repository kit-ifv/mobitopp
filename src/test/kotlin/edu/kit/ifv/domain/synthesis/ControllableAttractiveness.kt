package edu.kit.ifv.domain.synthesis
import edu.kit.ifv.domain.shared.behavior.Attractiveness
import edu.kit.ifv.domain.shared.behavior.AttractivenessModel
import edu.kit.ifv.domain.shared.behavior.asAttractiveness
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.MaximalZone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.utils.collections.cartesianProduct

class ControllableAttractiveness(zones: Collection<MaximalZone>) : AttractivenessModel {
    constructor() : this(emptyList())

    val attractivenessMap: MutableMap<Pair<LocationId, ActivityType>, Attractiveness> =
        zones.map { it.id }.cartesianProduct(
            LegacyActivityType.entries,
        ).associateWith { Attractiveness.DEFAULT }.toMutableMap()

    override fun attractivenessFor(zone: LocationId, activityType: ActivityType): Attractiveness = attractivenessMap[
        Pair(
            zone,
            activityType,
        ),
    ] ?: 0.0.asAttractiveness()

    operator fun set(zone: LocationId, activityType: ActivityType, value: Double) {
        attractivenessMap[Pair(zone, activityType)] = value.asAttractiveness()
    }

    operator fun set(zone: LocationId, value: Double) {
        LegacyActivityType.entries.forEach {
            this[zone, it] = value
        }
    }
}

fun Collection<MaximalZone>.spawnAttractiveness() = ControllableAttractiveness(this)
