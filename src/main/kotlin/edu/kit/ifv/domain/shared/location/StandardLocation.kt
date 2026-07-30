package edu.kit.ifv.domain.shared.location
import edu.kit.ifv.core.modelsteps.resources.Repository
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.location.attributes.StandardLocationAttributes
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel

/**
 * The bog-standard location used in mobitopp. That means we know the zone, position and a RoadAccess.
 */

interface StandardLocation :
    Location<StandardLocationAttributes>,
    HasZoneCorrespondence {
    override val zoneId get() = attributes.zoneId
    val regionType get() = attributes.regionType

    fun toRecord(): ZonedRoadAccessLocationRecord = ZonedRoadAccessLocationRecord(
        this.zoneId,
        this.attributes.roadAccess,
        this.position,
    )

    companion object {
        @Suppress("MagicNumber")
        private val invalidPoint = object : Point(Coordinate(0.0, .0), PrecisionModel(), 4326) {}
        private val invalidLocationId: LocationId = LocationId.INVALID

        private val invalidZone: Zone<HasRegionType> = object : Zone<HasRegionType> {
            override val zoneId: ZoneId = ZoneId(-1L)
            override val attributes: HasRegionType = object : HasRegionType {
                override val regionType: RegionType = RegioStaR17.LARGE_CITY_METRO
            }
            override val centroidLocation: Point
                get() = error("Accessing centroid on unknown location should not work")
        }

        operator fun invoke(
            locationId: LocationId,
            position: Point,
            zone: Zone<HasRegionType>,
            roadAccess: RoadAccess,
        ): StandardLocation = StandardLocationImpl(locationId, position, zone, roadAccess)

        val LOCATION_UNKNOWN = StandardLocation(
            invalidLocationId,
            invalidPoint,
            invalidZone,
            RoadAccess.INVALID,
        )

        fun fromId(zoneId: ZoneId) = StandardLocation(
            invalidLocationId,
            invalidPoint,
            zoneLookup.getOrPut(zoneId) {
                invalidZone
            },
            RoadAccess.INVALID,
        )

        fun fromPoint(point: Point) = StandardLocation(invalidLocationId, point, invalidZone, RoadAccess.INVALID)

        private val zoneLookup: MutableMap<ZoneId, Zone<HasRegionType>> = mutableMapOf()
    }
}

context(locationRepo: Repository<StandardLocation, LocationId>)
fun List<LocationId>.toStandardLocations(): List<StandardLocation> = map { locationRepo.require(it) }

context(locationRepo: Repository<StandardLocation, LocationId>)
fun LocationId.toStandardLocation(): StandardLocation = locationRepo.require(this)
