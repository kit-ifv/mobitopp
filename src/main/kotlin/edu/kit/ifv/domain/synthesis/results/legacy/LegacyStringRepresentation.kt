package edu.kit.ifv.domain.synthesis.results.legacy
import edu.kit.ifv.domain.shared.location.ZonedRoadAccessLocationRecord

/**
 * Converts the Location to the standard representation found in legacy mobitopp input files which is the format
 * (x,y: roadId, accessShare), i.e. (lon,lat: ...) for WGS84, as read by `PointAndRoadPositionParser`.
 */
fun ZonedRoadAccessLocationRecord.legacyStringRepresentation(): String =
    "(${position.x},${position.y}: ${roadAccess.roadId}, ${roadAccess.position.toDouble()})"
