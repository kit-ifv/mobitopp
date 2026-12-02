package edu.kit.ifv.domain.shared.datastructure.matrix
import edu.kit.ifv.core.datastructure.matrix.DoubleMatrix
import edu.kit.ifv.core.datastructure.matrix.IndexEncoder
import edu.kit.ifv.core.datastructure.matrix.MappedDoubleMatrix
import edu.kit.ifv.domain.shared.datastructure.matrix.visum.VisumMatrixParser
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import java.nio.file.Path

class StandardMatrix private constructor(
    override val matrix: DoubleMatrix,
    private val indexLookup: Map<ZoneId, Int>,
    private val sourcePath: Path?,
) : ZoneIdMatrix,
    MappedDoubleMatrix<HasZoneCorrespondence> {

    override fun getMatrixD(): DoubleMatrix = matrix

    override val converter: IndexEncoder<HasZoneCorrespondence> = IndexEncoder {
        // by zone: the matrix has one row per zone, locations (e.g. a LocationId) are mapped to their zone
        indexLookup[it.zoneId] ?: throw NoSuchElementException(
            "There is no zone id in the lookup ${it.zoneId} (of $it). Source: ${sourcePath ?: "undefined"}",
        )
    }
    val size get() = keys.size
    val keys = indexLookup.keys

    override fun getIndexed(rowIndex: Int, columnIndex: Int): Double = matrix[rowIndex, columnIndex]

    override fun equals(other: Any?): Boolean {
        if (other !is StandardMatrix) return false
        return matrix == other.matrix && indexLookup == other.indexLookup
    }

    override fun hashCode(): Int {
        var result = matrix.hashCode()
        result = 31 * result + indexLookup.hashCode()
        return result
    }
    companion object {
        /**
         * Represents a matrix of values parsed from a Visum file.
         *
         * @param path The path to the Visum file.
         * @param converter Function to convert Double to generic type O.
         */
        fun parseAsVisumMatrix(path: Path): StandardMatrix {
            val (matrixData, indexData) = VisumMatrixParser(path)
            return fromValues(matrixData, indexData, path)
        }

        fun fromValues(values: DoubleArray, zoneIds: Array<ZoneId>, sourcePath: Path? = null): StandardMatrix {
            require(values.size == zoneIds.size * zoneIds.size) {
                "Cannot create a matrix from values ${values.size} when ${zoneIds.size} is not matching"
            }
            val doubleMatrix = DoubleMatrix(values, zoneIds.size)
            val indexLookup = zoneIds.withIndex().associate { (index, zoneId) -> zoneId to index }
            return StandardMatrix(doubleMatrix, indexLookup, sourcePath)
        }

        fun fromValues(values: Collection<Double>, zoneIds: Collection<ZoneId>): StandardMatrix = fromValues(
            values.toDoubleArray(),
            zoneIds.toTypedArray(),
        )
    }
}
