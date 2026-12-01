package edu.kit.ifv.domain.shared.location

import edu.kit.ifv.domain.shared.location.attributes.StandardLocationAttributes
import edu.kit.ifv.domain.shared.location.parser.LocationBinaryRecord
import edu.kit.ifv.utils.codes.Encodable

/**
 * Attributes of an opportunity: the location attributes plus the [purpose] it was generated for and its
 * [attractivity], its share of the attractivity of the zone for that purpose.
 */
class OpportunityAttributes<out P>(location: StandardLocationAttributes, val purpose: P, val attractivity: Double) :
    StandardLocationAttributes by location

/**
 * A location generated in advance for a purpose, e.g. a workplace, see [LocationIndex]. Location files store the
 * [purpose] by its code, so writing requires an [Encodable] purpose such as an activity type.
 */
data class OpportunityLocation<out P>(
    private val location: StandardLocation,
    val purpose: P,
    val attractivity: Double,
) : StandardLocation by location {
    override val attributes = OpportunityAttributes(location.attributes, purpose, attractivity)

    /** The code of the purpose in location files. */
    val purposeCode: Int
        get() = requireNotNull(purpose as? Encodable) { "Purpose $purpose of location $id has no code" }.code

    override fun simplify() = LocationBinaryRecord(id, position, attributes.roadAccess, purposeCode, attractivity)

    override fun toString(): String = "$id: ${position.x},${position.y},$zoneId,$purpose"
}
