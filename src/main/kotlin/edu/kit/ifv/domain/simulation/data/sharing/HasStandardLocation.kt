package edu.kit.ifv.domain.simulation.data.sharing
import edu.kit.ifv.domain.shared.location.LocationId

interface HasStandardLocation {
    val location: LocationId
}
