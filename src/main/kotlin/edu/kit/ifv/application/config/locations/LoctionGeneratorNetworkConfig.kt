package edu.kit.ifv.application.config.locations

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import edu.kit.ifv.domain.shared.location.road.ZoneLinkSelection
import edu.kit.ifv.domain.shared.location.road.ZoneRoadPosition
import edu.kit.ifv.units.meters
import java.nio.file.Path

/**
 * @property file Visum net file; defaults to the zone file if that is a Visum net file.
 * @property srid CRS of the coordinates in the net file; defaults to `zones.srid` for the zone file, else WGS84.
 * @property roadAccess how locations are matched to links.
 */
data class NetworkConfig(val file: Path? = null, val srid: Int? = null, val roadAccess: RoadMatching = NearestLink)

/** How locations are matched to links of the road network. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "by")
@JsonSubTypes(
    JsonSubTypes.Type(NearestMidpoint::class, name = "NEAREST_MIDPOINT"),
    JsonSubTypes.Type(NearestLink::class, name = "NEAREST_LINK"),
    JsonSubTypes.Type(NearestLinkInZone::class, name = "NEAREST_LINK_IN_ZONE"),
)
sealed interface RoadMatching

/** The link with the closest midpoint (`MidpointLocatableGraph`). */
data object NearestMidpoint : RoadMatching

/** The link with the closest point of the whole network (`NearestLinkLocatableGraph`). */
data object NearestLink : RoadMatching

/**
 * The closest link of the location's zone (`ZonedLocatableGraph`).
 *
 * @property minLengthInZone length in m inside the zone, only used by [LinkSelection.MIN_LENGTH_IN_ZONE].
 */
data class NearestLinkInZone(
    val linkSelection: LinkSelection = LinkSelection.TOUCHING,
    val minLengthInZone: Double? = null,
    val roadPosition: ZoneRoadPosition = ZoneRoadPosition.NEAREST_ON_LINK,
) : RoadMatching {
    fun zoneLinkSelection(): ZoneLinkSelection = when (linkSelection) {
        LinkSelection.CONTAINED -> ZoneLinkSelection.Contained

        LinkSelection.TOUCHING -> ZoneLinkSelection.Touching

        LinkSelection.MIN_LENGTH_IN_ZONE -> ZoneLinkSelection.MinLengthInZone(
            requireNotNull(minLengthInZone) { "linkSelection MIN_LENGTH_IN_ZONE requires minLengthInZone" }.meters,
        )
    }
}

/** YAML names of [ZoneLinkSelection]. */
enum class LinkSelection { CONTAINED, TOUCHING, MIN_LENGTH_IN_ZONE }
