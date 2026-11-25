package edu.kit.ifv.domain.shared.location.zone
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class ZoneId(val value: Long) :
    Comparable<ZoneId>,
    HasZoneCorrespondence {

    override val zoneId: ZoneId
        get() = this

    /**
     * Compares this object with the specified object for order. Returns zero if this object is equal
     * to the specified [other] object, a negative number if it's less than [other], or a positive number
     * if it's greater than [other].
     */
    override fun compareTo(other: ZoneId): Int = value.compareTo(other.value)

    /**
     * Translate to a [LocationId] without a local Id.
     * @see LocationId
     */
    fun toLocationId(): LocationId = LocationId.create(this)

    companion object {
        val INVALID = ZoneId(-1)
    }
}

fun Number.toZoneId() = ZoneId(this.toLong())
