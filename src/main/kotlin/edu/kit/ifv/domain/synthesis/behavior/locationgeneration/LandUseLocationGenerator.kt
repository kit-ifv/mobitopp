package edu.kit.ifv.domain.synthesis.behavior.locationgeneration

import edu.kit.ifv.LandUseZone
import edu.kit.ifv.Srid
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.LandUseIndex
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.PurposeWeights
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse.ZoneGeometryProvider
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.PlacementStrategy
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.UniformPointInArea
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess.ConnectedPoint
import edu.kit.ifv.domain.synthesis.behavior.locationgeneration.roadaccess.RoadConnection
import edu.kit.ifv.toSrid
import edu.kit.ifv.utils.random.Histogram
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * CRS of the positions of generated locations: WGS84, because location files are read as WGS84 (legacy format
 * `LONG:LAT,ROAD_ID,ROAD_POS`, see `PointAndRoadPositionParser.parseWGS`).
 *
 * TODO make the CRS of locations configurable in a simulation-wide config (not the location generation config), so
 *  that generation, location writer and parser use the same CRS.
 */
val LOCATION_SRID: Int = Srid.WGS84.code

/**
 * Generates [count] new locations in a zone for a purpose (activity type, HOME, WORK, ...), drawing from [random].
 * The positions of the locations are in [LOCATION_SRID].
 */
fun interface LocationGenerator<in ZONE, in P> {
    fun generate(zone: ZONE, purpose: P, count: Int, random: Random): List<StandardLocation>
}

// TODO select a location from a predefined list of POIs e.g. OSM export?

/**
 * Land-use based location generator. A location is generated in three stages:
 *
 * 1. **Sub-area selection**: the zone is split into its land-use sub-areas. One sub-area is drawn randomly weighted
 *    by`area * weight(purpose, landUseType)`.
 *    If no sub-area has a positive weight, sub-areas are drawn by area only; if the zone has no land use at all, the
 *    whole zone is used.
 * 2. **Placement** given in [placement]: select a coordinate inside the selected land use area:
 *    either [UniformPointInArea] or
 *    [edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement.BuildingPlacement].
 * 3. **Road access** given in [roadConnection]: optionally determine road access point for the generated location.
 *    Road access contains: link, the position along it; optionally the location is moved onto the road, see [RoadConnection].
 *    Without [roadConnection] (or if no link is found) the road access is [RoadAccess.INVALID].
 *
 * The same generator serves homes, workplaces and other opportunities; only the purpose (and thereby the weights)
 * differs. Random numbers are drawn from the generator passed to [generate], see [LocationService].
 *
 * @param landUse land-use index, can be shared by the generators of several purposes.
 *
 * @param weights land-use weights per purpose, see [PurposeWeights].
 * @param zoneGeometry provides the zone polygon, see [ZoneGeometryProvider].
 * @param srid metric CRS of all geometric calculations (areas, sampling, distances to roads); the generated
 * positions are converted to [LOCATION_SRID].
 */
@Suppress("LongParameterList")
class LandUseLocationGenerator<Z : HasRegionType, P, T>(
    private val landUse: LandUseIndex<T>,
    private val weights: PurposeWeights<P, T>,
    private val zoneGeometry: ZoneGeometryProvider<Zone<Z>>,
    private val srid: Int,
    private val placement: PlacementStrategy = UniformPointInArea,
    private val roadConnection: RoadConnection? = null,
) : LocationGenerator<Zone<Z>, P> {

    /** The whole zone (without land-use type, used as fallback) and its land-use sub-areas. */
    private class ZoneAreas<T>(val zone: LandUseZone<T?>, val landUse: List<LandUseZone<T>>)

    private val areasByZone = ConcurrentHashMap<ZoneId, ZoneAreas<T>>()

    private fun areasOf(zone: Zone<Z>): ZoneAreas<T> = areasByZone.getOrPut(zone.zoneId) {
        val geometry = zoneGeometry.geometryOf(zone).toSrid(srid)
        ZoneAreas(LandUseZone(null, geometry), landUse.cut(geometry))
    }

    override fun generate(zone: Zone<Z>, purpose: P, count: Int, random: Random): List<StandardLocation> {
        if (count <= 0) return emptyList()
        val areas = areasOf(zone)

        val candidates = areas.landUse
        val pointsPerArea: List<Pair<LandUseZone<T?>, Int>> = if (candidates.isEmpty()) {
            System.err.println("Zone ${zone.zoneId.value}: no land use for $purpose, using the whole zone area.")
            listOf(areas.zone to count)
        } else {
            val weighted = candidates.map { it.area.area * weights.weight(purpose, it.type) }
            // all weights 0: sub-areas by their area, so points are uniform over the land use of the zone
            val used = if (weighted.sum() > 0.0) weighted else candidates.map { it.area.area }
            val histogram = Histogram(
                "land use of zone ${zone.zoneId.value} for $purpose",
                used.indices.associateWith { used[it] },
            )
            List(count) { histogram.drawValue(random) }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedBy { it.key }
                .map { (i, n) -> candidates[i] to n }
        }

        return pointsPerArea
            .flatMap { (subArea, n) -> placement.place(subArea, n, random) }
            .shuffled(random)
            .map { point ->
                val connected = roadConnection?.connect(point, zone.zoneId, srid, random)
                    ?: ConnectedPoint(point, RoadAccess.INVALID)
                val position = connected.point.toSrid(LOCATION_SRID)
                StandardLocation(LocationId.next(zone), position, zone, connected.roadAccess)
            }
    }
}
