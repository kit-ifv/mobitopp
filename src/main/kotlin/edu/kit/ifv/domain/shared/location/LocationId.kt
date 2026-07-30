package edu.kit.ifv.domain.shared.location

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
     * Returns the location id without ZoneId.
     */
    fun getLocationLong() = value and LOCATION_MASK

    /**
     * Compares this object with the specified object for order. Returns zero if this object is equal
     * to the specified [other] object, a negative number if it's less than [other], or a positive number
     * if it's greater than [other].
     */
    override fun compareTo(other: LocationId): Int = value.compareTo(other.value)

    companion object {
        private const val LOCATION_BITS = 26

        private const val LOCATION_MASK = (1L shl LOCATION_BITS) - 1L

        /**
         * Constructor for an id
         */
        fun create(zoneId: ZoneId, locationId: Long): LocationId {
            require(locationId in 0..LOCATION_MASK) {
                "LocationId darf maximal $LOCATION_MASK sein."
            }

            val combined = (zoneId.value shl LOCATION_BITS) or (locationId and LOCATION_MASK)
            return LocationId(combined)
        }

        val INVALID = LocationId(-1)

        private var GLOBAL_LOCATION_ID_GENERATOR = 0L
            get() = field.also { field++ }

        fun next(zoneId: ZoneId): LocationId = create(zoneId, GLOBAL_LOCATION_ID_GENERATOR)
    }
}
