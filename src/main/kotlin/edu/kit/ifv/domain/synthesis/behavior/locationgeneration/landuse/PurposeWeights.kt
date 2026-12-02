package edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse

import edu.kit.ifv.utils.csv.DefaultCsvReader
import java.nio.file.Path

/**
 * Weight of a land-use type for a purpose represents how attractive e.g. residential land is for HOME.
 *
 * The selection probability of a sub-area for location placement is based on its area * this weight.
 *
 * Types without a weight for a purpose P should return 0, so they never receive locations for that purpose.
 */
fun interface PurposeWeights<in P, in T> {
    fun weight(purpose: P, type: T): Double

    companion object {
        /**
         * Reads weights from a CSV file with one row per purpose and type, e.g.
         * ```
         * activityType;landUseType;weight
         * HOME;11100;1
         * WORK;12100;1
         * ```
         * Purpose and type columns are decoded with [purposeDecoder] and [typeDecoder].
         * Unknown combinations get weight 0. //TODO maybe log warning?
         */
        @Suppress("LongParameterList")
        fun <P, T> fromCsv(
            file: Path,
            purposeDecoder: (String) -> P,
            typeDecoder: (String) -> T,
            purposeColumn: String = "activityType",
            typeColumn: String = "landUseType",
            weightColumn: String = "weight",
        ): PurposeWeights<P, T> {
            val table: Map<P, Map<T, Double>> = DefaultCsvReader(file).rows()
                .map { row ->
                    Triple(
                        purposeDecoder(row(purposeColumn)),
                        typeDecoder(row(typeColumn)),
                        row(weightColumn).toDouble(),
                    )
                }
                .groupBy({ it.first }, { it.second to it.third })
                .mapValues { (_, weights) -> weights.toMap() }
            return PurposeWeights { purpose, type -> table[purpose]?.get(type) ?: 0.0 }
        }
    }
}
