package edu.kit.ifv.domain.shared.location
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.attributes.StandardLocationAttributes
import edu.kit.ifv.domain.shared.location.parser.LocationBinaryRecord
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.utils.binary.Simplifiable
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel

/**
 * The bog-standard location used in mobitopp. That means we know the zone, position and a RoadAccess.
 */

interface StandardLocation :
    Location<StandardLocationAttributes>,
    Simplifiable<LocationBinaryRecord>,
    HasZoneCorrespondence {
    override val zoneId get() = id.zoneId
    val regionType get() = attributes.regionType

    fun toRecord(): ZonedRoadAccessLocationRecord = ZonedRoadAccessLocationRecord(
        this.id,
        this.attributes.roadAccess,
        this.position,
    )

    override fun simplify() = LocationBinaryRecord(
        this.id, this.position, this.attributes.roadAccess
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
            override val id: LocationId = LocationId.next(zoneId)
        }

        operator fun invoke(
            locationId: LocationId,
            position: Point,
            zone: Zone<HasRegionType>,
            roadAccess: RoadAccess,
        ): StandardLocation = StandardLocationImpl(locationId, position, zone, roadAccess)

        operator fun invoke(
            position: Point,
            zone: Zone<HasRegionType>,
            roadAccess: RoadAccess,
        ): StandardLocation = StandardLocationImpl(LocationId.next(zone), position, zone, roadAccess)

        /**
         * Represents an invalid Location.
         * Caution: Only with invalid locationId
         */
        val LOCATION_UNKNOWN = StandardLocation(
            invalidLocationId,
            invalidPoint,
            invalidZone,
            RoadAccess.INVALID,
        )

        /**
         * Only for testing. Has a valid LocationId.
         */
        fun createTestLocation(
            id: Number? = null,
            zone: Zone<HasRegionType> = invalidZone,
            position: Point = invalidPoint,
            roadAccess: RoadAccess = RoadAccess.INVALID
        ) = StandardLocation(
            locationId = if (id == null) LocationId.next(zone) else LocationId.create(zone.zoneId, id.toLong()),
            position,
            zone,
            roadAccess,
        )

        fun fromZoneId(any: HasZoneCorrespondence) = StandardLocation(
            invalidLocationId,
            invalidPoint,
            zoneLookup.getOrPut(any.zoneId) {
                invalidZone
            },
            RoadAccess.INVALID,
        )

        fun fromPoint(point: Point) = StandardLocation(invalidLocationId, point, invalidZone, RoadAccess.INVALID)

        private val zoneLookup: MutableMap<ZoneId, Zone<HasRegionType>> = mutableMapOf()
    }
}
