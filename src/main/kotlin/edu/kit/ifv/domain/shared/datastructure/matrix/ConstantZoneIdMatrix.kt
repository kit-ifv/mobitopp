package edu.kit.ifv.domain.shared.datastructure.matrix
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence

/**
 * Return a single value for every request.
 */
class ConstantZoneIdMatrix(val value: Double) : ZoneIdMatrix {
    override fun get(row: HasZoneCorrespondence, column: HasZoneCorrespondence): Double = value
    override fun getIndexed(rowIndex: Int, columnIndex: Int): Double = value
}
