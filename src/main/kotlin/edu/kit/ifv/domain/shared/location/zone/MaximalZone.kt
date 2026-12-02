package edu.kit.ifv.domain.shared.location.zone
import edu.kit.ifv.Mutable
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasCentroid
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.MaximumZoneAttributes
import org.locationtech.jts.geom.Point

@Mutable
open class MaximalZone(override val id: LocationId, override val attributes: MaximumZoneAttributes) :
    Zone<MaximumZoneAttributes> {
    val parkingPlaces get() = attributes.parkingPlaces
    val isDestination get() = attributes.isDestination
    override val centroidLocation: Point = centroidLocation()
}

private fun <T> Zone<T>.centroidLocation(): Point where T : HasRegionType, T : HasCentroid = this.attributes.centroid
