package edu.kit.ifv.domain.shared.location
import edu.kit.ifv.domain.shared.location.jts.JTSDistanceCalculator
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.zone.attributes.HasLocationId
import edu.kit.ifv.units.Distance
import org.locationtech.jts.geom.Point

interface Location<out L> : HasLocationId {
    val position: Point
    val attributes: L
    fun distance(other: Location<*>): Distance = JTSDistanceCalculator.distance(position, other.position)

    companion object {
        fun of(id: LocationId, point: Point): Location<*> = LocationImpl(id, point)

        @Suppress("MagicNumber")
        fun utm(id: LocationId, x: Double, y: Double): Location<*> = of(id, PointCreator.createUTM(x, y))

        fun utm(id: LocationId, string: String): Location<*> {
            val (x, y) = string.split(",").take(2)
            return utm(id, x.toDouble(), y.toDouble())
        }

        fun wgs(id: LocationId, x: Double, y: Double): Location<*> = of(id, PointCreator.createWGS(x, y))
    }
}
