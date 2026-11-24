package edu.kit.ifv.domain.shared.location

import edu.kit.ifv.core.modelsteps.LOCATION_ID_GENERATOR
import edu.kit.ifv.domain.shared.location.generator.LocationIdGenerator
import edu.kit.ifv.domain.shared.location.generator.withNewLocations
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class LocationId(val value: Long) :
    Comparable<LocationId>,
    HasZoneCorrespondence {

    override val zoneId: ZoneId
        get() = ZoneId(value ushr LOCATION_BITS)

    /**
     * Returns the location id without zone.
     */
    fun getLocalId() = value and LOCATION_MASK

    /**
     * Checks if the location id only bears the [ZoneId].
     */
    fun containsOnlyZone() = (getLocalId() <= 0L) && (value ushr LOCATION_BITS != 0L)

    /**s
     * Returns the zoneId as LocationId instance.
     */
    fun getZoneIdLocation(): LocationId = create(zoneId)


    /**
     * Compares this object with the specified object for order. Returns zero if this object is equal
     * to the specified [other] object, a negative number if it's less than [other], or a positive number
     * if it's greater than [other].
     */
    override fun compareTo(other: LocationId): Int = value.compareTo(other.value)

    companion object {
        const val LOCATION_BITS = 26

        const val LOCATION_MASK = (1L shl LOCATION_BITS) - 1L

        /**
         * Constructor for an id.
         */
        fun create(zoneId: ZoneId, localId: Long = 0): LocationId {
            return LOCATION_ID_GENERATOR.create(zoneId, localId)
        }

        val INVALID = LocationId(-1)

        fun next(zone: HasZoneCorrespondence): LocationId = LOCATION_ID_GENERATOR.next(zone)

        /**
         * Registers an id that was loaded from outside (csv, binary cache) so [next] never hands it out again.
         * Only ever increases the generator's counter.
         */
        fun advancePast(id: LocationId) = LOCATION_ID_GENERATOR.advancePast(id)

        /** Allows [next] to create new location ids. See [LocationIdGenerator.allowNewLocations]. */
        fun allowNewLocations() = LOCATION_ID_GENERATOR.allowNewLocations()

        /** Forbids [next], so only existing locations can be used. See [LocationIdGenerator.forbidNewLocations]. */
        fun forbidNewLocations() = LOCATION_ID_GENERATOR.forbidNewLocations()

        /** Runs [block] with new locations allowed and restores the previous state afterwards. */
        fun <R> withNewLocations(block: () -> R): R = LOCATION_ID_GENERATOR.withNewLocations(block)
    }
}

fun Number.toLocationId(zoneId: ZoneId = ZoneId.INVALID): LocationId = LocationId.create(zoneId,this.toLong())
