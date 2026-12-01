package edu.kit.ifv.domain.shared.location.road

import edu.kit.ifv.LinkInfo
import edu.kit.ifv.VisumNode
import edu.kit.ifv.domain.shared.location.Location
import edu.kit.ifv.domain.shared.location.attributes.HasRoadAccess
import org.jgrapht.Graph

/**
 * A locatable graph is a representation of the road network, where in addition to the usual graph utility, a location
 * can be assigned to a road edge.
 *
 * How the edge is determined depends on the implementation, e.g. [MidpointLocatableGraph],
 * [NearestLinkLocatableGraph] or [ZonedLocatableGraph].
 */
interface LocatableGraph :
    Graph<VisumNode, LinkInfo>,
    VisumLinkIdLocator,
    RoadAccessLocator {

    /** The link of the [roadAccessFor] the location, or [Long.MIN_VALUE] if there is none. */
    override fun linkIdFor(location: Location<*>): Long =
        roadAccessFor(location.position, location.id.zoneId)?.roadId ?: Long.MIN_VALUE

    /** Returns the link id already stored in the road access of the [location]. */
    fun readVisumLinkId(location: Location<HasRoadAccess>): Long = location.attributes.roadAccess.roadId

    /** Determines the link id for the [location], see [linkIdFor]. */
    fun visumLinkId(location: Location<*>): Long = linkIdFor(location)
}
