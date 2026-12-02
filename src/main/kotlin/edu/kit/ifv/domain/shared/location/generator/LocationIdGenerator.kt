package edu.kit.ifv.domain.shared.location.generator

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence

interface LocationIdGenerator {
    fun create(zoneId: ZoneId, localId: Long = 0): LocationId

    /**
     * Draws a new id. Only allowed while new locations are allowed, see [allowNewLocations].
     * @throws IllegalStateException if new locations are forbidden.
     */
    fun next(zone: HasZoneCorrespondence): LocationId

    /**
     * Makes sure ids handed out by [next] come after [id], e.g. after loading locations with existing ids.
     * The counter is only ever increased, so calling this with a smaller id has no effect.
     * Works regardless of whether new locations are allowed, since loading does not create locations.
     */
    fun advancePast(id: LocationId)

    /** Whether [next] may currently hand out new ids. */
    val newLocationsAllowed: Boolean

    /** Allows [next] to hand out new ids, e.g. while synthesizing locations. */
    fun allowNewLocations()

    /**
     * Forbids [next] from handing out new ids, so only locations that already exist (e.g. from a repository) can be
     * used. Explicit ids via [create] and loading via [advancePast] stay possible.
     */
    fun forbidNewLocations()
}

/**
 * Runs [block] with new locations allowed and afterwards restores the previous state, also when [block] throws.
 * Not meant to be used from several threads with different expectations at the same time, since the state is shared.
 */
inline fun <R> LocationIdGenerator.withNewLocations(block: () -> R): R {
    val allowedBefore = newLocationsAllowed
    allowNewLocations()
    try {
        return block()
    } finally {
        if (!allowedBefore) forbidNewLocations()
    }
}
