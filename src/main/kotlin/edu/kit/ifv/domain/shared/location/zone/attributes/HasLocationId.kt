package edu.kit.ifv.domain.shared.location.zone.attributes

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.utils.Identifiable

interface HasLocationId : Identifiable<LocationId> {
    override val id: LocationId
}
