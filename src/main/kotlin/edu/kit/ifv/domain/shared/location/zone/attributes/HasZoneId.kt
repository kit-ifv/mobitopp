package edu.kit.ifv.domain.shared.location.zone.attributes
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.utils.Identifiable

interface HasZoneId :
    Identifiable<ZoneId>,
    HasZoneCorrespondence {
    @Deprecated("Use zoneId to avoid ambiguity", ReplaceWith("zoneId"))
    override val id: ZoneId get() = zoneId
    override val zoneId: ZoneId
}
