package edu.kit.ifv.domain.shared.location.generator

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.LocationId.Companion.LOCATION_BITS
import edu.kit.ifv.domain.shared.location.LocationId.Companion.LOCATION_MASK
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import java.util.concurrent.atomic.AtomicLong

class SimpleLocationIdGenerator : LocationIdGenerator {
    /**
     * The next local id handed out by [next]. Shared across all zones. Starts at 1, since local id 0 is the id of the
     * zone itself (see [LocationId.containsOnlyZone]), e.g. a zone centroid.
     */
    private val idCounter = AtomicLong(1L)

    @Volatile
    override var newLocationsAllowed: Boolean = false
        private set

    /**
     * Caution: This methode don't check, if localId is already taken !!!
     */
    override fun create(zoneId: ZoneId, localId: Long): LocationId {
        require(localId in 0..LOCATION_MASK) {
            "LocationId darf maximal $LOCATION_MASK sein."
        }

        val combined = (zoneId.value shl LOCATION_BITS) or (localId and LOCATION_MASK)
        return LocationId(combined)
    }

    override fun next(zone: HasZoneCorrespondence): LocationId {
        check(newLocationsAllowed) {
            "Creating new locations is forbidden at this point of the simulation. " +
                "Reuse a location from the repository, or create it inside allowNewLocations()/withNewLocations { }. " +
                "Given zone: ${zone.zoneId}."
        }
        return create(zone.zoneId, idCounter.getAndIncrement())
    }

    override fun allowNewLocations() {
        newLocationsAllowed = true
    }

    override fun forbidNewLocations() {
        newLocationsAllowed = false
    }

    override fun advancePast(id: LocationId) {
        if (id.value < 0) return // invalid ids (e.g. LocationId.INVALID) carry no local id
        val next = id.getLocalId() + 1
        idCounter.accumulateAndGet(next, ::maxOf)
    }
}
