package edu.kit.ifv.domain.synthesis.behavior.locationgeneration.placement

import edu.kit.ifv.LandUseZone
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Envelope
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.MultiPoint
import org.locationtech.jts.geom.Point
import org.locationtech.jts.shape.random.RandomPointsBuilder
import kotlin.random.Random

/**
 * A [PlacementStrategy] places [count] points inside an already selected land-use sub-area.
 * All geometries are in the metric CRS of the given sub-area.
 */
fun interface PlacementStrategy {
    fun place(subArea: LandUseZone<*>, count: Int, random: Random): List<Point>
}

/**
 * Uniform random points inside the sub-area (JTS rejection sampling).
 */
object UniformPointInArea : PlacementStrategy {
    override fun place(subArea: LandUseZone<*>, count: Int, random: Random): List<Point> =
        randomPointsIn(subArea.area, count, random)
}

/**
 * Draws [count] uniform random points inside [geometry] with the JTS [RandomPointsBuilder] (rejection sampling in
 * the bounding box). The builder is fed by [random] instead of `Math.random()`, so results are reproducible.
 */
internal fun randomPointsIn(geometry: Geometry, count: Int, random: Random): List<Point> {
    if (count <= 0) return emptyList()
    val builder = object : RandomPointsBuilder(geometry.factory) {
        override fun createRandomCoord(env: Envelope): Coordinate = createCoord(
            env.minX + env.width * random.nextDouble(),
            env.minY + env.height * random.nextDouble(),
        )
    }
    builder.setExtent(geometry)
    builder.setNumPoints(count)
    val points = builder.geometry as MultiPoint
    return List(count) { (points.getGeometryN(it) as Point).also { p -> p.srid = geometry.srid } }
}
