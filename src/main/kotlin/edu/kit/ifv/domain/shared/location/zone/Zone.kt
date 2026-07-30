package edu.kit.ifv.domain.shared.location.zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneId
import org.locationtech.jts.geom.Point

interface Zone<out T> : HasZoneId {
    val attributes: T
    val centroidLocation: Point

    operator fun contains(location: HasZoneCorrespondence): Boolean = zoneId == location.zoneId
}
