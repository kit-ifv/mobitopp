package edu.kit.ifv.domain.shared.location
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import org.locationtech.jts.geom.Point

data class ZonedRoadAccessLocationRecord(val id: LocationId, val roadAccess: RoadAccess, val position: Point)
