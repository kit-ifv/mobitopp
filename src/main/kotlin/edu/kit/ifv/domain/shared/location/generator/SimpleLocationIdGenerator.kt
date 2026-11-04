package edu.kit.ifv.domain.shared.location.generator

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationId.Companion.LOCATION_BITS
import edu.kit.ifv.domain.shared.location.LocationId.Companion.LOCATION_MASK
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence

class SimpleLocationIdGenerator : LocationIdGenerator {
    private var idCounter = 0L

    /**
     * Caution: This methode don't check, if localId is already taken !!!
     */
    override fun create(
        zoneId: ZoneId,
        localId: Long
    ): LocationId {
        require(localId in 0..LOCATION_MASK) {
            "LocationId darf maximal $LOCATION_MASK sein."
        }

        val combined = (zoneId.value shl LOCATION_BITS) or (localId and LOCATION_MASK)
        return LocationId(combined)
    }

    override fun next(zone: HasZoneCorrespondence): LocationId {
        return create(zone.zoneId, nextLocalId())
    }

    override fun setMinId(
        zoneId: ZoneId,
        localId: Long
    ) {
        idCounter = localId
    }

    private fun nextLocalId() = idCounter++
}