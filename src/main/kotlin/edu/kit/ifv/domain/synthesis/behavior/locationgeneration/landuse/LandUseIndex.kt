package edu.kit.ifv.domain.synthesis.behavior.locationgeneration.landuse

import edu.kit.ifv.LandUseModel
import edu.kit.ifv.LandUseZone
import edu.kit.ifv.cookieCut
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.attributes.HasGeometricEmbedding
import edu.kit.ifv.toSrid
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.index.strtree.STRtree

/**
 * Provides the polygon of a zone. The geometry must have an SRID; the generator converts it to its metric CRS.
 */
fun interface ZoneGeometryProvider<in ZONE> {
    fun geometryOf(zone: ZONE): Geometry

    companion object {
        /** Uses the geometry stored in the zone attributes. */
        fun <Z : HasGeometricEmbedding> fromAttributes() = ZoneGeometryProvider<Zone<Z>> { it.attributes.geometry }
    }
}

/**
 * Spatial index of a [LandUseModel] (converted to [srid]) that cuts zones into their land-use sub-areas with
 * mobiToppIO's [cookieCut]. The index preselects the land-use polygons near a zone, so large land-use data sets can be
 * processed.
 */
class LandUseIndex<T>(landUse: LandUseModel<T>, srid: Int) {

    private val tree = STRtree().apply {
        landUse.forEach { zone ->
            val area = zone.area.toSrid(srid)
            insert(area.envelopeInternal, LandUseZone(zone.type, area))
        }
        build()
    }

    /** The land-use sub-areas of [zoneGeometry] (in [srid]): one [LandUseZone] per land-use type and polygon part. */
    fun cut(zoneGeometry: Geometry): List<LandUseZone<T>> {
        @Suppress("UNCHECKED_CAST")
        val candidates = tree.query(zoneGeometry.envelopeInternal) as List<LandUseZone<T>>
        return candidates.cookieCut(zoneGeometry).flatMap { (type, areas) -> areas.map { LandUseZone(type, it) } }
    }
}
