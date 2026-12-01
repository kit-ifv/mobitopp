package edu.kit.ifv.application.config.locations

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/** How a location is placed inside its zone. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "by")
@JsonSubTypes(
    JsonSubTypes.Type(AroundCentroid::class, name = "AROUND_CENTROID"),
    JsonSubTypes.Type(RandomInLandUse::class, name = "RANDOM_IN_LAND_USE"),
    JsonSubTypes.Type(Buildings::class, name = "BUILDINGS"),
    JsonSubTypes.Type(BuildingsByType::class, name = "BUILDINGS_BY_TYPE"),
)
sealed interface LocationAlgorithm

/** A random point around the zone centroid (`AssignAroundPoint`), ignoring land use. [radius] in m. */
data class AroundCentroid(val radius: Double = DEFAULT_RADIUS) : LocationAlgorithm {
    private companion object {
        const val DEFAULT_RADIUS = 100.0
    }
}

/** A land-use sub-area drawn by weight, then a random point in it (`UniformPointInArea`). */
data object RandomInLandUse : LocationAlgorithm

/** Algorithms placing locations at building centroids inside the drawn land-use sub-area. */
sealed interface BuildingAlgorithm : LocationAlgorithm {
    /** Buildings of this purpose; defaults to `global.buildings`. */
    val buildings: TypedGeometrySource?
}

/**
 * Buildings drawn by weight (`BuildingPlacement`), regardless of their type. [keepDrawnBuildings] `false` gives each
 * building at most one location; if not set, `global.keepDrawnBuildings` applies.
 */
data class Buildings(override val buildings: TypedGeometrySource? = null, val keepDrawnBuildings: Boolean? = null) :
    BuildingAlgorithm {
    fun keep(globalDefault: Boolean): Boolean = keepDrawnBuildings ?: globalDefault
}

/**
 * Buildings drawn per type (`BuildingPlacementByType`); whether a type keeps receiving locations is set globally
 * (`global.keepDrawnBuildings`, `global.keepDrawnBuildingsByType`).
 *
 * @property buildingTypes comma separated building types this purpose selects from, e.g. `house, apartments`;
 * all types if not set.
 */
data class BuildingsByType(override val buildings: TypedGeometrySource? = null, val buildingTypes: String? = null) :
    BuildingAlgorithm {
    /** The selectable building types, `null` for all types. */
    val types: Set<String>?
        get() = buildingTypes?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()

    fun selects(type: String): Boolean = types?.contains(type) ?: true
}
