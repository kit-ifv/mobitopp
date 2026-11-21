package edu.kit.ifv.domain.shared.datastructure.matrix
import edu.kit.ifv.core.datastructure.matrix.TranslatedDoubleMatrix
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence

/**
 * A specialization of [core.datastructure.matrix.TranslatedDoubleMatrix] for zone-based indices.
 *
 * Provides efficient lookups by [HasZoneCorrespondence] (unboxed)
 */
interface ZoneIdMatrix : TranslatedDoubleMatrix<HasZoneCorrespondence> {
    override operator fun get(row: HasZoneCorrespondence, column: HasZoneCorrespondence): Double
    fun getIndexed(rowIndex: Int, columnIndex: Int): Double
}
