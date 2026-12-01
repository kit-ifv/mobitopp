package edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement

import edu.kit.ifv.LandUseModel
import edu.kit.ifv.LandUseZone
import edu.kit.ifv.toSrid
import edu.kit.ifv.units.Area
import edu.kit.ifv.units.AreaUnit
import edu.kit.ifv.units.squareMeters
import edu.kit.ifv.utils.random.Histogram
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.prep.PreparedGeometryFactory
import org.locationtech.jts.index.strtree.STRtree
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * A building reduced to what location placement needs.
 *
 * @property centroid centroid of the footprint; locations in this building are placed here.
 * @property footprintArea footprint area. Weight of building for random draw is area in square meters.
 */
data class Building(val centroid: Point, val footprintArea: Area) {
    /** Probability weight of the building when drawing buildings of a sub-area. */
    val weight: Double get() = footprintArea.toDouble(AreaUnit.SQUARE_METERS)

    companion object {
        /**
         * Reduces building footprints with their type (e.g. the OSM `building` tag), as parsed by the land-use
         * parsers of mobiToppIO, to [Building]s in [srid]. Footprints without area are skipped.
         */
        fun <B> fromFootprints(footprints: LandUseModel<B>, srid: Int): List<Pair<B, Building>> =
            footprints.mapNotNull { footprint ->
                val area = footprint.area.toSrid(srid)
                val centroid = area.centroid.also { it.srid = srid }
                if (area.area > 0.0) footprint.type to Building(centroid, area.area.squareMeters) else null
            }
    }
}

/**
 * Places locations at the centroids of [buildings] inside the selected sub-area.
 *
 * On first use of a sub-area (a land-use polygon within a zone, as cut by the generator) the buildings whose centroid
 * lies in it are collected. Each location then draws one of them with probability proportional to its
 * [Building.weight]. With [keepDrawnBuildings] a building can receive any number of locations; otherwise it is
 * removed from the sub-area after it was drawn, so it receives at most one location. Sub-areas without (remaining)
 * buildings get [UniformPointInArea] points.
 */
class BuildingPlacement(buildings: Collection<Building>, private val keepDrawnBuildings: Boolean = true) :
    PlacementStrategy {

    private val tree by lazy {
        STRtree().apply {
            buildings.forEach { insert(it.centroid.envelopeInternal, it) }
            build()
        }
    }

    // sub-areas are cached per zone
    private val pools = ConcurrentHashMap<LandUseZone<*>, BuildingPool>()

    private fun poolOf(subArea: LandUseZone<*>): BuildingPool = pools.computeIfAbsent(subArea) {
        val prepared = PreparedGeometryFactory.prepare(subArea.area)

        @Suppress("UNCHECKED_CAST")
        val candidates = tree.query(subArea.area.envelopeInternal) as List<Building>
        BuildingPool(candidates.filter { prepared.covers(it.centroid) })
    }

    /** Total weight of the buildings still available in [subArea]. */
    fun availableWeight(subArea: LandUseZone<*>): Double = poolOf(subArea).totalWeight()

    /** Draws the centroid of one available building of [subArea], or `null` if there is none. */
    fun draw(subArea: LandUseZone<*>, random: Random): Point? =
        poolOf(subArea).draw(random, remove = !keepDrawnBuildings)?.centroid

    override fun place(subArea: LandUseZone<*>, count: Int, random: Random): List<Point> =
        List(count) { draw(subArea, random) ?: UniformPointInArea.place(subArea, 1, random).single() }
}

/**
 * Places locations in buildings like [BuildingPlacement] but additionally distinguishing building types.
 * Draws a type randomly weighted by available buildings in the sub-area, then draws a building of that type.
 *
 * [keepDrawnBuildings] can be defined per type, e.g. remove detached houses after one household, keep apartment
 * blocks for many.
 *
 * @param buildings buildings with their type, e.g. from [Building.fromFootprints].
 */
class BuildingPlacementByType<B>(buildings: Collection<Pair<B, Building>>, keepDrawnBuildings: (B) -> Boolean) :
    PlacementStrategy {

    private val placements: List<BuildingPlacement> = buildings
        .groupBy({ it.first }, { it.second })
        .map { (type, buildings) -> BuildingPlacement(buildings, keepDrawnBuildings(type)) }

    override fun place(subArea: LandUseZone<*>, count: Int, random: Random): List<Point> = List(count) {
        // without any available building, a type is drawn uniformly and its empty pool returns null
        val point = if (placements.isEmpty()) {
            null
        } else {
            val weights = placements.indices.associateWith { placements[it].availableWeight(subArea) }
            placements[Histogram("building types", weights).drawValue(random)].draw(subArea, random)
        }
        point ?: UniformPointInArea.place(subArea, 1, random).single()
    }
}

/** The buildings of one sub-area, drawn by weight; thread safe. */
private class BuildingPool(buildings: List<Building>) {
    private val available = buildings.toMutableList()
    private var total = available.sumOf { it.weight }

    // rebuilt on the next draw after a building was removed
    private var histogram: Histogram<Int>? = null

    @Synchronized
    fun totalWeight(): Double = total

    @Synchronized
    fun draw(random: Random, remove: Boolean): Building? {
        if (available.isEmpty()) return null
        val buildings = histogram
            ?: Histogram("buildings", available.indices.associateWith { available[it].weight }).also { histogram = it }
        val i = buildings.drawValue(random)
        val building = available[i]
        if (remove) {
            available[i] = available.last()
            available.removeAt(available.lastIndex)
            total = available.sumOf { it.weight }
            histogram = null
        }
        return building
    }
}
