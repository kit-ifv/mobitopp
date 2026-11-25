package edu.kit.ifv.domain.shared.location.zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasLocationId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import org.locationtech.jts.geom.Point

interface Zone<out T> :
    HasLocationId,
    HasZoneCorrespondence {
    val attributes: T
    val centroidLocation: Point

    override val zoneId: ZoneId
        get() = id.zoneId

    /**
     * Checks if a location contains to a zone by its id.
     */
    operator fun contains(location: HasZoneCorrespondence): Boolean = zoneId == location.zoneId
}
