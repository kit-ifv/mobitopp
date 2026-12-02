package edu.kit.ifv.domain.shared.location.zone.attributes

import edu.kit.ifv.domain.shared.location.zone.ZoneId

/**
 * Interface providing a reference to a zone without Identifiable.
 * Useful for entities with different ids.
 * @see ZoneId
 * @see edu.kit.ifv.utils.Identifiable
 */
interface HasZoneCorrespondence {
    /**
     * Returns the correspondence id to a zone
     */
    val zoneId: ZoneId
}
