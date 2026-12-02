package edu.kit.ifv.application.config.locations

import com.fasterxml.jackson.annotation.JsonCreator
import java.nio.file.Path
import kotlin.io.path.Path

/** Settings shared by home locations and opportunities. */
sealed interface PurposeLocationConfig {
    /** How a location is placed in its zone; `null` for opportunities using `sameAs`. */
    val location: LocationAlgorithm?

    /** Whether and how the location gets road access, see [RoadAccessConfig]. */
    val nearestRoadAccess: RoadAccessConfig

    /** Land-use polygons of this purpose; overrides `global.landUse`. */
    val landUse: TypedGeometrySource?

    /** Land-use weights of this purpose; overrides the global CSV. */
    val landUseWeights: LandUseWeightsConfig?
}

/**
 * Road access of a purpose. In YAML either `nearestRoadAccess: true|false` or an object.
 *
 * @property snapToRoad moves the location onto its road position; otherwise it keeps the placed coordinate.
 * @property addLateralDistance moves the snapped location perpendicular to the road by a random distance up to
 * `global.maxLateralDistance`; requires [snapToRoad].
 */
data class RoadAccessConfig(
    val enabled: Boolean = true,
    val snapToRoad: Boolean = false,
    val addLateralDistance: Boolean = false,
) {
    companion object {
        val DISABLED = RoadAccessConfig(enabled = false)

        @JvmStatic
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        fun fromBoolean(enabled: Boolean) = if (enabled) RoadAccessConfig() else DISABLED
    }
}

/**
 * Land-use weights, either from a CSV [file] or inline [weights] (land-use type -> weight). In YAML the file can be
 * given as plain path (`landUseWeights: weights.csv`).
 *
 * @property purposeColumn if set, only rows whose purpose column equals [label] are used; otherwise all rows apply
 * to the purpose.
 * @property label value of [purposeColumn] whose rows are used, e.g. `EDUCATION` for `EDUCATION_PRIMARY`; defaults
 * to the name of the purpose using the weights.
 */
data class LandUseWeightsConfig(
    val file: Path? = null,
    val purposeColumn: String? = null,
    val label: String? = null,
    val typeColumn: String = "landUseType",
    val weightColumn: String = "weight",
    val weights: Map<String, Double>? = null,
) {
    companion object {
        @JvmStatic
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        fun fromFile(file: String) = LandUseWeightsConfig(file = Path(file))
    }
}

/**
 * @property purpose purpose name used for the land-use weights.
 */
data class HomeLocationConfig(
    override val location: LocationAlgorithm,
    override val nearestRoadAccess: RoadAccessConfig = RoadAccessConfig.DISABLED,
    override val landUse: TypedGeometrySource? = null,
    override val landUseWeights: LandUseWeightsConfig? = null,
    val purpose: String = "HOME",
) : PurposeLocationConfig

/**
 * @property numberOfLocations how many locations are generated per zone.
 * @property sameAs name of a purpose defined before whose location generation (placement, land-use weights, road
 * access, land use and building pools) this purpose shares; then [location], [nearestRoadAccess], [landUse] and
 * [landUseWeights] must not be set.
 */
data class OpportunityConfig(
    val numberOfLocations: NumberOfLocationsModelConfig,
    override val location: LocationAlgorithm? = null,
    override val nearestRoadAccess: RoadAccessConfig = RoadAccessConfig.DISABLED,
    override val landUse: TypedGeometrySource? = null,
    override val landUseWeights: LandUseWeightsConfig? = null,
    val sameAs: String? = null,
) : PurposeLocationConfig
