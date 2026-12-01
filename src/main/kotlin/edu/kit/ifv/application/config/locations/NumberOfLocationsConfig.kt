package edu.kit.ifv.application.config.locations

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import java.nio.file.Path

/**
 * How many opportunity locations are generated per zone, and their attractivities (sizes).
 *
 * `ATTRACTIVITY` is the old name of `ATTRACTIVITY_UNIFORM` and still accepted.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "by")
@JsonSubTypes(
    JsonSubTypes.Type(FromUniformAttractivity::class, names = ["ATTRACTIVITY_UNIFORM", "ATTRACTIVITY"]),
    JsonSubTypes.Type(FromScaledLogNormalAttractivity::class, name = "ATTRACTIVITY_SCALED_LOGNORMAL"),
    JsonSubTypes.Type(ConstantPerZone::class, name = "CONSTANT"),
    JsonSubTypes.Type(FromCsv::class, name = "CSV"),
)
sealed interface NumberOfLocationsModelConfig

/** Number of locations from the zone attractivity of the purpose; requires `global.attractivity`. */
sealed interface FromAttractivity : NumberOfLocationsModelConfig {
    /** Average attractivity per location: the number of locations is the zone attractivity divided by it. */
    val averageSize: Double
}

/**
 * Zone attractivity of the purpose divided by [averageSize] (attractivity per location), at least one in zones with
 * attractivity. All locations of a zone get the same attractivity: the zone attractivity divided by their number.
 */
data class FromUniformAttractivity(override val averageSize: Double = 1.0) : FromAttractivity

/**
 * Number of locations as [FromUniformAttractivity], but the locations of a zone get different attractivities: each
 * location draws a size from a log-normal distribution, `exp(stdDeviation * N(0, 1))`, and the sizes are scaled so
 * that they sum up to the zone attractivity. A few locations are then larger than the average, many smaller.
 *
 * @property stdDeviation standard deviation of the logarithm of the sizes (`sigma` of the log-normal distribution);
 * `0` gives the same attractivity to all locations as [FromUniformAttractivity].
 */
data class FromScaledLogNormalAttractivity(
    override val averageSize: Double = 1.0,
    val stdDeviation: Double = DEFAULT_STD_DEVIATION,
) : FromAttractivity {
    private companion object {
        const val DEFAULT_STD_DEVIATION = 0.25
    }
}

/** The same number of locations in every zone. */
data class ConstantPerZone(val perZone: Int) : NumberOfLocationsModelConfig

/** Number of locations per zone read from a CSV file. */
data class FromCsv(val file: Path, val zoneColumn: String = "zoneId", val countColumn: String = "count") :
    NumberOfLocationsModelConfig
