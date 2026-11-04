package edu.kit.ifv.domain.shared.location.generator

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence

interface LocationIdGenerator {
    fun create(zoneId: ZoneId, localId: Long = 0): LocationId
    fun next(zone: HasZoneCorrespondence): LocationId
    fun setMinId(zoneId: ZoneId, localId: Long)
}